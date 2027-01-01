// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.material.icons.outlined.Css
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TouchApp
import app.maket.ui.components.sheetWindow
import app.maket.model.TextAlignment
import androidx.compose.runtime.SideEffect
import app.maket.ui.components.EditorUndo
import app.maket.ui.components.ModalMark
import app.maket.ui.components.untouchable
import app.maket.ui.components.Modals
import app.maket.ui.components.Typing
import app.maket.ui.components.altHeld
import app.maket.ui.components.holdClickable
import app.maket.ui.components.onRightClick
import app.maket.ui.components.shiftHeld
import app.maket.ui.components.slideTarget
import app.maket.ui.components.slideToMenu
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.BorderOuter
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Add
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.systemBars
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PhotoSizeSelectSmall
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.pressScale
import app.maket.ui.bleed
import app.maket.ui.bleedPad
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.menuItemHeight
import app.maket.ui.components.menuItemInset
import app.maket.ui.components.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.data.AppLifecycle
import app.maket.data.AppSettings
import app.maket.model.Document
import app.maket.model.FramePresets
import app.maket.model.NodeType
import app.maket.model.ZOrder
import app.maket.platform.PlatformBackHandler
import app.maket.platform.isDesktopPlatform
import app.maket.platform.pickImageBytes
import app.maket.ui.Motion
import androidx.compose.animation.animateContentSize
import app.maket.ui.components.RenameDialog
import app.maket.ui.components.ConnectedActions
import app.maket.ui.components.GroupLabel
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.Tip
import app.maket.ui.icons.MaketIcons
import app.maket.ui.tr
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(FlowPreview::class)
@Composable
fun EditorScreen(
    initial: Document,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onSave: (Document) -> Unit,
    onExit: (Document) -> Unit,
    initialSelection: Set<String> = emptySet(),
    initialDockOpen: Boolean = false,
    initialPrototype: Boolean = false,
    initialProtoOpen: Pair<String, Int>? = null,
    initialProtoPick: String? = null,
    /** For the tests: the state this screen works with. */
    onState: (EditorState) -> Unit = {},
) {
    val state = remember(initial.id) { EditorState(initial).apply { selection = initialSelection; prototypeMode = initialPrototype; protoOpen = initialProtoOpen; protoPick = initialProtoPick; dockOpen = initialDockOpen; onState(this) } }
    // The file's Material colours (its colors.xml) for the library while it's open; back to the app's on leaving
    androidx.compose.runtime.LaunchedEffect(state.document.colorScheme, state.document.colorSeed, state.document.roleValues) { state.useFileColors() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { DesignColors.useDocument("", 0xFF6750A4) } }
    state.settings = settings
    SideEffect { state.changeSettings = { f -> val s = f(state.settings); state.settings = s; onSettingsChange(s) } }
    app.maket.ui.Tips.enabled = settings.showHints
    state.canvasIsDark = canvasBackground(state).luminanceApprox() < 0.5f
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    // Where messages stand when nothing covers the bottom bar: over it, in the middle of the canvas
    var messagesAt by remember { mutableStateOf(Offset.Unspecified) }
    val focusManager = LocalFocusManager.current
    val rootFocus = remember { FocusRequester() }
    val drawer = rememberSideDrawerState()
    var renamingDoc by remember { mutableStateOf(false) }
    var showShortcuts by remember { mutableStateOf(false) }
    var showLayersPanel by remember { mutableStateOf(true) }
    // Side panel widths (desktop): dragged live by their edges, remembered between sessions
    var layersW by remember { mutableStateOf(settings.layersWidth) }
    var propsW by remember { mutableStateOf(settings.propertiesWidth) }
    var inserting by remember { mutableStateOf(false) }
    var actionSheet by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        snapshotFlow { state.document }.drop(1).collect { AppLifecycle.pending = it }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.document }.drop(1).debounce(700).collect {
            onSave(it)
            if (AppLifecycle.pending === it) AppLifecycle.pending = null
        }
    }
    LaunchedEffect(state) {
        state.messages.collect { msg ->
            snackbar.currentSnackbarData?.dismiss()
            launch {
                val undo = msg in state.undoableMessages
                val r = snackbar.showSnackbar(
                    msg, actionLabel = if (undo) tr("Undo", "Вернуть") else null,
                    duration = if (undo) androidx.compose.material3.SnackbarDuration.Long else androidx.compose.material3.SnackbarDuration.Short,
                )
                if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) { Haptics.play(Haptic.CLICK); state.undo() }
            }
        }
    }
    LaunchedEffect(Unit) {
        try {
            rootFocus.requestFocus()
        } catch (_: Exception) {
        }
    }

    fun exit() {
        state.finishTextEditing()
        onExit(state.document)
    }

    fun insertImage() {
        scope.launch {
            // One picture fills / replaces when asked to; otherwise several can come at once (Figma's Place image)
            if (state.imageFillTarget != null || state.imageReplaceTarget != null) {
                val bytes = pickImageBytes()
                if (bytes != null) state.insertImage(bytes) else { state.imageFillTarget = null; state.imageReplaceTarget = null }
            } else {
                val all = app.maket.platform.pickImagesBytes()
                if (all.size == 1) state.insertImage(all[0]) else if (all.isNotEmpty()) state.insertImages(all)
            }
        }
    }
    SideEffect { state.pickImage = ::insertImage }

    fun insertVideo(into: String?) {
        scope.launch {
            var file = ""
            val picked = app.maket.platform.pickVideo { ext -> file = app.maket.data.VideoStore.fresh(ext); app.maket.data.VideoStore.path(file) } ?: return@launch
            val info = app.maket.platform.videoInfo(picked.path)
            if (info == null || info.width < 2 || info.height < 2) {
                app.maket.platform.deleteFile(picked.path)
                state.toast(tr("Couldn’t open this video", "Не удалось открыть видео"))
            } else state.insertVideo(file, info, picked.name, into)
        }
    }
    SideEffect { state.pickVideo = ::insertVideo }
    // Videos on the canvas
    val stage = remember(state) { VideoStage(scope) }
    SideEffect { state.videos = stage }
    androidx.compose.runtime.DisposableEffect(stage) { onDispose { stage.close(); if (VideoStage.playing === stage) VideoStage.playing = null; state.videos = null } }
    // (they play on while you work: only another page, Play mode or the layer's removal takes them off)
    val films = remember(state.nodes) { state.nodes.filter { it.video != null }.map { it.id } }
    LaunchedEffect(films, state.pageId, state.presenting) { state.syncVideos() }

    // System clipboard for SVG paste (Figma's "Copy as SVG", code from icon sites)
    val systemClipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    SideEffect {
        state.systemClipText = { systemClipboard.getText()?.text }
        if (isDesktopPlatform) state.systemClipTake = { systemClipboard.setText(androidx.compose.ui.text.AnnotatedString(it)) }
    }
    SideEffect { state.work = { scope.launch(block = it) } }
    // Files dragged onto the canvas: pictures, videos, SVG; a Noderaft file opens
    SideEffect {
        state.dropFiles = { files, at ->
            val world = state.toWorld(if (at == Offset.Unspecified) state.canvasCenter() else at)
            fun ext(f: app.maket.platform.DroppedFile) = f.name.substringAfterLast('.', "").lowercase()
            val pics = files.filter { ext(it) in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp") }
            val films = files.filter { ext(it) in setOf("mp4", "mov", "m4v", "webm", "mkv", "avi") }
            val svgs = files.filter { ext(it) == "svg" }
            val ours = files.filter { ext(it) == "noderaft" || ext(it) == "fig" }
            // Plugins: their code, a .zip, a folder, an AI's answer saved as text
            val plugin = files.filter { ext(it) in setOf("zip", "js", "ts", "mjs", "json", "html", "htm", "txt", "md") || it.folder != null }
            if (plugin.isNotEmpty()) state.plugins.take(tr("Reading the plugin…", "Читаем плагин…")) {
                val dir = plugin.singleOrNull()?.folder
                if (dir != null) app.maket.plugins.PluginReader.read(app.maket.plugins.readPluginFolder(dir).orEmpty(), dir, dir)
                else app.maket.plugins.PluginReader.read(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { plugin.flatMap { f -> f.folder?.let { app.maket.plugins.readPluginFolder(it)?.map { (n, b) -> "${f.name}/$n" to b } } ?: listOfNotNull(f.read()?.let { f.name to it }) } }, plugin.first().name)
            }
            scope.launch {
                state.selection = emptySet()
                if (pics.isNotEmpty()) {
                    val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { pics.take(60).mapNotNull { it.read() } }
                    if (bytes.isNotEmpty()) { state.insertImages(bytes); state.centerSelectionAt(world) }
                }
                svgs.forEach { f -> f.read()?.decodeToString()?.let { if (state.importSvgText(it, f.name.substringBeforeLast('.'))) state.centerSelectionAt(world) } }
                films.forEach { f ->
                    val name = app.maket.data.VideoStore.fresh(ext(f))
                    val path = app.maket.data.VideoStore.path(name)
                    val info = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { if (f.copyTo(path)) app.maket.platform.videoInfo(path) else null }
                    if (info == null || info.width < 2 || info.height < 2) { app.maket.platform.deleteFile(path); state.toast(tr("Couldn’t open this video", "Не удалось открыть видео")) }
                    else { state.insertVideo(name, info, f.name.substringBeforeLast('.'), null); state.centerSelectionAt(world) }
                }
                ours.forEach { f -> f.read()?.let { app.maket.ui.home.IncomingFiles.offer(it) } }
                if (pics.isEmpty() && films.isEmpty() && svgs.isEmpty() && ours.isEmpty() && plugin.isEmpty()) state.toast(tr("This kind of file can’t be placed", "Такие файлы вставить нельзя"))
            }
        }
    }

    fun importSvgFile() {
        scope.launch {
            // Several at once; any type, since file managers label .svg / .xml inconsistently (the content decides)
            val files = app.maket.platform.pickAnyFiles(listOf("*/*"))
            state.importMarkupFiles(files)
        }
    }

    fun pasteSvg() {
        val t = systemClipboard.getText()?.text.orEmpty()
        val drawings = svgsIn(t)
        if (drawings.size > 1) state.importMarkupFiles(drawings.mapIndexed { i, svg -> "SVG ${i + 1}.svg" to svg.encodeToByteArray() })
        else if (drawings.size == 1) state.importMarkup(drawings[0], "SVG")
        else if (xmlKind(t) != XmlKind.UNKNOWN) state.importMarkup(t, "XML")
        else state.toast(tr("No SVG or XML code in the clipboard", "В буфере обмена нет кода SVG или XML"))
    }

    // (pictures of the app made by the build: the file's second page, played)
    if ("play" in app.maket.StartAt) LaunchedEffect(Unit) { kotlinx.coroutines.delay(2500); state.document.pages.getOrNull(1)?.let { state.selectPage(it.id) }; state.play() }
    if ("plugin" in app.maket.StartAt) LaunchedEffect(Unit) { kotlinx.coroutines.delay(2500); state.plugins.start(app.maket.plugins.PluginSamples.of("shades")) }
    PlatformBackHandler(enabled = !state.presenting) {
        when {
            drawer.isOpen -> scope.launch { drawer.close() }
            state.editingTextId != null -> state.finishTextEditing()
            state.contextMenuAt != null -> state.contextMenuAt = null
            state.libraryOpen -> state.libraryOpen = false
            state.shapeBuilder != null -> state.shapeBuilderCancel()
            state.editingPathId != null -> state.finishPen()
            state.tool != Tool.SELECT -> state.tool = Tool.SELECT
            state.dockOpen -> state.dockOpen = false
            // (in the phone's motion panel: first out of the page one has gone into)
            state.motion.on && state.motion.height > 0f && state.motion.goBack() -> {}
            state.selection.isNotEmpty() -> state.clearSelection()
            state.motion.on -> state.motion.leave()
            // Back from prototyping returns to designing before it leaves the file
            state.prototypeMode -> state.setPrototypeMode(false)
            else -> exit()
        }
    }

    // Play mode grows in over the editor and fades back out
    PlayOverlay(state)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .focusRequester(rootFocus)
            .focusable()
            .onKeyEvent { handleShortcut(state, it, ::insertImage) }
    ) {
        val expanded = maxWidth >= 840.dp
        // "Layers and pages" asked for from elsewhere (the command palette)
        LaunchedEffect(state.layersRequest) { if (state.layersRequest > 0) { if (expanded) showLayersPanel = true else drawer.open() } }
        val density = LocalDensity.current
        val onCanvasFocus = {
            focusManager.clearFocus()
            try {
                rootFocus.requestFocus()
            } catch (_: Exception) {
            }
            Unit
        }
        SideEffect { state.focusEditor = onCanvasFocus }
        androidx.compose.runtime.DisposableEffect(state) {
            val back = { state.undo() }; val forth = { state.redo() }
            EditorUndo.undo = back; EditorUndo.redo = forth
            onDispose { if (EditorUndo.undo === back) { EditorUndo.undo = null; EditorUndo.redo = null } }
        }
        // Keys that reach the window with nothing focused (say, right after a dialog closed) still work
        androidx.compose.runtime.DisposableEffect(state) {
            app.maket.platform.WindowKeys.handler = { e -> handleShortcut(state, e, ::insertImage) }
            onDispose { app.maket.platform.WindowKeys.handler = null }
        }
        val menu: @Composable (Offset) -> Unit = { pos ->
            Box(Modifier.offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }) {
                val desktopMenu = isDesktopPlatform && expanded
                DropdownMenu(
                    expanded = state.contextMenuAt != null, onDismissRequest = { state.contextMenuAt = null }, atPoint = desktopMenu,
                    segmented = desktopMenu, shape = if (desktopMenu) RoundedCornerShape(18.dp) else MaterialTheme.shapes.large,
                    containerColor = if (desktopMenu) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    if (desktopMenu) DesktopContextMenu(state, pos, onDismiss = { state.contextMenuAt = null }, onInsertImage = ::insertImage)
                    else ActionMenu(state, compact = !expanded, onDismiss = { state.contextMenuAt = null }, onInsertImage = ::insertImage)
                }
            }
        }
        val hasSelection = state.selection.isNotEmpty() && state.editingPathId == null
        // (while a text is typed the dock steps aside: with the keyboard up it would lie over the very text; it is back after)
        val showDock = !expanded && hasSelection && state.dockOpen && !state.prototypeMode && state.editingTextId == null
        val showDockNow = androidx.compose.runtime.rememberUpdatedState(showDock)
        val showProtoDock = !expanded && state.prototypeMode && state.dockOpen
        val motionPhone = !expanded && state.motion.on
        MotionClock(state)
        // The screen being animated comes into view above the panel
        LaunchedEffect(motionPhone, expanded && state.motion.on, state.motion.rootId) {
            if (!motionPhone) {
                // On a computer, when the strip under the canvas has come up and some of the screen is out of sight
                val r = state.motion.root.takeIf { state.motion.on } ?: return@LaunchedEffect
                kotlinx.coroutines.delay(450)
                val a = state.toScreen(Offset(r.x, r.y)); val b = state.toScreen(Offset(r.x + r.w, r.y + r.h))
                if (a.x < 0f || a.y < 0f || b.x > state.canvasSize.width || b.y > state.canvasSize.height) state.zoomToRect(androidx.compose.ui.geometry.Rect(r.x, r.y, r.x + r.w, r.y + r.h), 2f)
                return@LaunchedEffect
            }
            repeat(30) { if (state.motion.height <= 0f) androidx.compose.runtime.withFrameNanos { } }
            // (until the editor knows how much of the canvas is left)
            repeat(3) { androidx.compose.runtime.withFrameNanos { } }
            state.motion.root?.let { state.zoomToRect(androidx.compose.ui.geometry.Rect(it.x, it.y, it.x + it.w, it.y + it.h), 4f) }
        }
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // Tell the viewport how much of the canvas is covered by floating chrome
        state.insetTop = with(density) { (statusTop + 64.dp + 52.dp).toPx() }
        state.insetBottom = if (motionPhone) state.motion.height + with(density) { 12.dp.toPx() } else with(density) { 104.dp.toPx() }

        val content: @Composable () -> Unit = {
            Row(Modifier.fillMaxSize().imePadding()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                if (expanded && showLayersPanel) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.width(layersW.dp).fillMaxHeight()) {
                        Column(Modifier.statusBarsPadding()) {
                            // The floating top bar lives over the canvas, not here: just a small gap
                            Spacer(Modifier.height(12.dp))
                            LayersPanel(state, Modifier.fillMaxSize())
                        }
                    }
                    PanelSplitter(
                        onDrag = { dx -> layersW = (layersW + dx).coerceIn(200f, 520f) },
                        onDone = { onSettingsChange(settings.copy(layersWidth = layersW)) },
                        onReset = { layersW = 272f; onSettingsChange(settings.copy(layersWidth = 272f)) },
                    )
                }
                Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { state.plugins.canvas = it.boundsInWindow() }) {
                    EditorCanvas(state, Modifier.fillMaxSize(), onCanvasFocus = onCanvasFocus, contextMenu = menu)
                    // Eyedropper: a loupe over the canvas; lifting the finger takes the colour
                    state.eyedropper?.let { pick -> EyedropperOverlay(state, pick = pick) }

                    // ---------------- floating top chrome
                    val expressiveUi = app.maket.ui.theme.isExpressive
                    Column(
                        // Expressive: floating toolbars under the status bar; Material 3: an app bar from the very top
                        Modifier.fillMaxWidth().then(if (expressiveUi) Modifier.statusBarsPadding().padding(top = 12.dp) else Modifier),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FloatingTopBar(
                            state = state,
                            expanded = expanded,
                            settings = settings,
                            onSettingsChange = onSettingsChange,
                            onBack = ::exit,
                            onRename = { renamingDoc = true },
                            onPages = { if (expanded) showLayersPanel = true else scope.launch { drawer.open() } },
                            onShortcuts = { showShortcuts = true },
                            onInsertImage = ::insertImage,
                        )
                        Column(
                            Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp).widthIn(max = 520.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Variations of this page: a quiet switcher, only when there are some
                            VariationSwitcher(state)
                            PluginRunning(state)
                            AnimatedVisibility(
                                settings.showHints && !state.prototypeMode && !motionPhone,
                                enter = fadeIn(Motion.effects()) + expandVertically(Motion.intSizeSmooth, clip = false),
                                exit = fadeOut(Motion.effects()) + shrinkVertically(Motion.intSizeSmooth, clip = false),
                            ) {
                                // New here: five first steps done by hand; later, the gestures in one card
                                if (settings.lesson <= Lesson.ALL) LessonCard(state, settings.lesson, expanded, onDone = { onSettingsChange(settings.copy(lesson = it)) })
                                else if (settings.lesson != Lesson.OVER) HintCard(expanded) { onSettingsChange(settings.copy(showHints = false)) }
                            }
                            // Prototype mode's first steps (a tip: off with the other tips in Settings)
                            AnimatedVisibility(
                                settings.showHints && state.prototypeMode && !settings.protoCoachDone,
                                enter = fadeIn(Motion.effects()) + expandVertically(Motion.intSizeSmooth, clip = false),
                                exit = fadeOut(Motion.effects()) + shrinkVertically(Motion.intSizeSmooth, clip = false),
                            ) {
                                ProtoCoach(state, onDone = { onSettingsChange(settings.copy(protoCoachDone = true)) })
                            }
                            // The timeline's, on the phone: one short step at a time
                            AnimatedVisibility(
                                settings.showHints && motionPhone && !settings.motionCoachDone,
                                enter = fadeIn(Motion.effects()) + expandVertically(Motion.intSizeSmooth, clip = false),
                                exit = fadeOut(Motion.effects()) + shrinkVertically(Motion.intSizeSmooth, clip = false),
                            ) { MotionCoach(state, onDone = { onSettingsChange(settings.copy(motionCoachDone = true)) }) }
                            AnimatedVisibility(
                                state.tool != Tool.SELECT && settings.showHints,
                                enter = fadeIn(Motion.effects()),
                                exit = fadeOut(Motion.effects()),
                            ) {
                                val ee = app.maket.ui.theme.isExpressive
                                Surface(shape = CircleShape, color = if (ee) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.inverseSurface) {
                                    Text(
                                        state.tool.hint(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (ee) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.inverseOnSurface,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        state.nodes.isEmpty() && state.tool == Tool.SELECT,
                        enter = fadeIn(Motion.effects()),
                        exit = fadeOut(Motion.effects()),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        EmptyCanvas(state)
                    }

                    // ---------------- floating bottom chrome
                    // Expressive: everything floats 16 dp in; Material 3: the app bar is docked edge to edge at the
                    // bottom and only the things above it float
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .onGloballyPositioned { c -> val p = c.positionInRoot(); messagesAt = Offset(p.x + c.size.width / 2f, p.y) }
                            .then(if (expressiveUi) Modifier.navigationBarsPadding().padding(bottom = 16.dp, start = 16.dp, end = 16.dp) else Modifier),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PluginNotes(state, Modifier.align(Alignment.CenterHorizontally))

                        // A tap on ⊕: the frames to connect to, in a strip
                        AnimatedVisibility(
                            state.prototypeMode && state.protoPick != null,
                            enter = fadeIn(Motion.effects()) + slideInVertically(Motion.intOffsetSmooth) { it / 2 },
                            exit = fadeOut(Motion.effects()) + slideOutVertically(Motion.intOffsetSmooth) { it / 2 },
                            modifier = Modifier.align(Alignment.CenterHorizontally).then(if (expressiveUi) Modifier else Modifier.padding(horizontal = 16.dp)),
                        ) { ConnectPicker(state, app.maket.ui.components.lingering(state.protoPick)) }
                        AnimatedVisibility(
                            state.shapeBuilder != null,
                            enter = fadeIn(Motion.effects()),
                            exit = fadeOut(Motion.effects()),
                            modifier = Modifier.align(Alignment.CenterHorizontally).then(if (expressiveUi) Modifier else Modifier.padding(horizontal = 16.dp)),
                        ) { ShapeBuilderBar(state) }
                        AnimatedVisibility(
                            state.editingPathId != null,
                            enter = fadeIn(Motion.effects()),
                            exit = fadeOut(Motion.effects()),
                            modifier = Modifier.align(Alignment.CenterHorizontally).then(if (expressiveUi) Modifier else Modifier.padding(horizontal = 16.dp)),
                        ) { PointEditBar(state) }
                        // Fixed-height slot: layers + zoom, or shape variants — swapping never moves the bar below
                        if (!motionPhone) Box(Modifier.fillMaxWidth().then(if (expressiveUi) Modifier else Modifier.padding(horizontal = 16.dp)).height(52.dp)) {
                            val variants = !(hasSelection && !expanded) && (state.tool in ShapeTools || state.tool in DrawTools || (state.tool == Tool.SELECT && state.cursorVariants))
                            // Swapping controls ↔ tool variants: a quick cross-fade in place (no scaling, so nothing jumps),
                            // with room around them so their shadows aren't cut while they fade
                            val typing = state.editingTextId != null && !expanded
                            androidx.compose.animation.AnimatedVisibility(
                                visible = typing,
                                enter = fadeIn(Motion.fastEffects()),
                                exit = fadeOut(Motion.fastEffects()),
                                modifier = Modifier.align(Alignment.Center).bleed(),
                            ) {
                                Box(Modifier.bleedPad()) { TextStrip(state) }
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !variants && !typing,
                                enter = fadeIn(Motion.fastEffects()),
                                exit = fadeOut(Motion.fastEffects()),
                                modifier = Modifier.align(Alignment.CenterStart).bleed(),
                            ) {
                              Box(Modifier.bleedPad()) {
                                CanvasControls(
                                    state,
                                    onLayers = { if (expanded) showLayersPanel = !showLayersPanel else scope.launch { drawer.open() } },
                                    layersOn = expanded && showLayersPanel,
                                    compact = !expanded,
                                )
                              }
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = variants,
                                enter = fadeIn(Motion.fastEffects()),
                                exit = fadeOut(Motion.fastEffects()),
                                modifier = Modifier.align(Alignment.Center).bleed(),
                            ) {
                                Box(Modifier.bleedPad()) { ToolVariantsBar(state) }
                            }
                        }
                        // Prototyping on a phone: its own bar (leave · interactions · play) instead of the tools
                        if (!motionPhone) androidx.compose.animation.AnimatedContent(
                            targetState = state.prototypeMode && !expanded,
                            transitionSpec = {
                                (fadeIn(Motion.effects()) + scaleIn(Motion.smooth(), initialScale = 0.94f))
                                    .togetherWith(fadeOut(Motion.effects()) + scaleOut(Motion.smooth(), targetScale = 0.94f))
                            },
                            label = "protoBar",
                            modifier = Modifier.align(Alignment.CenterHorizontally).bleed(),
                        ) { proto ->
                          Box(Modifier.bleedPad()) {
                            if (proto) PrototypeBar(state)
                            else BottomBar(
                                state = state,
                                expanded = expanded,
                                showSelection = hasSelection && !expanded,
                                onInsertImage = ::insertImage,
                                onInsert = { inserting = true },
                                // Swipe right on the tools (already at the start) pulls the layers drawer out under the finger
                                edgeSwipe = if (expanded) null else drawer,
                                onLayers = { if (expanded) showLayersPanel = !showLayersPanel else scope.launch { drawer.open() } },
                            )
                          }
                        }
                    }

                    // The timeline with its keys (phone: a panel at the bottom; on a computer it is under the canvas)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = motionPhone,
                        enter = slideInVertically(Motion.intOffsetSmooth) { it }, exit = slideOutVertically(Motion.intOffsetSmooth) { it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) { MotionDock(state) }
                    // Property dock floats over everything at the bottom and opens only on request
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showDock,
                        // Solid all the way: the sheet slides, it never fades over the canvas
                        enter = slideInVertically(Motion.intOffsetSmooth) { it },
                        exit = slideOutVertically(Motion.intOffsetSmooth) { it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        PropertyDock(state, Modifier.untouchable { !showDockNow.value })
                    }
                    // The sheet opens itself (card → full screen); closed from outside it slides away
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showProtoDock,
                        enter = androidx.compose.animation.EnterTransition.None,
                        exit = slideOutVertically(Motion.intOffsetSmooth) { it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        PrototypeDock(state)
                    }

                    FilmCard(state, compact = !expanded)
                    // Component library
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.libraryOpen,
                        enter = slideInVertically(Motion.intOffsetSmooth) { it / 3 } + fadeIn(Motion.effects()),
                        exit = slideOutVertically(Motion.intOffsetSmooth) { it / 3 } + fadeOut(Motion.effects()),
                        modifier = Modifier.align(if (expanded) Alignment.BottomStart else Alignment.BottomCenter),
                    ) {
                        ComponentsPanel(
                            state,
                            compact = !expanded,
                            onClose = { state.libraryOpen = false },
                            modifier = Modifier.untouchable { !state.libraryOpen }.then(if (expanded) Modifier.padding(start = 16.dp, bottom = 16.dp).width(420.dp).fillMaxHeight(0.82f)
                            else Modifier.fillMaxWidth()),
                        )
                    }
                }
                }
                // The timeline, under the layers and the canvas
                androidx.compose.animation.AnimatedVisibility(expanded && state.motion.on, enter = expandVertically(Motion.intSizeSmooth), exit = shrinkVertically(Motion.intSizeSmooth)) {
                    MotionStrip(state, names = if (showLayersPanel) layersW.coerceIn(200f, 300f).dp else 208.dp, most = this@BoxWithConstraints.maxHeight)
                }
                }
                if (expanded) {
                    PanelSplitter(
                        onDrag = { dx -> propsW = (propsW - dx).coerceIn(260f, 560f) },
                        onDone = { onSettingsChange(settings.copy(propertiesWidth = propsW)) },
                        onReset = { propsW = 320f; onSettingsChange(settings.copy(propertiesWidth = 320f)) },
                    )
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.width(propsW.dp).fillMaxHeight()) {
                        DesignPanel(state, compact = false, modifier = Modifier.fillMaxSize().statusBarsPadding())
                    }
                }
            }
        }

        if (expanded) {
            content()
        } else {
            SideDrawer(
                drawer,
                // Concentric with the phone's screen corners: same curve, 8 dp inside
                cornerRadius = (app.maket.platform.deviceCornerRadius() - 8.dp).coerceAtLeast(20.dp),
                drawerContent = { LayersPanel(state, Modifier.fillMaxSize(), onItemChosen = { scope.launch { drawer.close() } }) },
                content = content,
            )
        }
        PluginLayer(state)
    }

    state.renamingId?.let { id ->
        val node = state.nodeMap[id]
        if (node == null) state.renamingId = null
        else RenameDialog(tr("Rename layer", "Переименовать слой"), node.name, onConfirm = { state.rename(id, it); state.renamingId = null }, onDismiss = { state.renamingId = null })
    }
    if (renamingDoc) {
        RenameDialog(tr("Rename file", "Название файла"), state.document.name, onConfirm = { state.renameDocument(it); renamingDoc = false }, onDismiss = { renamingDoc = false })
    }
    if (state.iconSheetFor != null) IconSwapSheet(state)
    if (state.varsSheet) VariablesSheet(state)
    if (state.variationsOpen) VariationsSheet(state)
    if (showShortcuts || state.shortcutsOpen) ShortcutsDialog { showShortcuts = false; state.shortcutsOpen = false }
    if (state.quickActionsOpen) {
        settingsCommands = { canvasSettingCommands(settings, onSettingsChange) }
        QuickActionsDialog(state, ::insertImage, { showShortcuts = true }) { state.quickActionsOpen = false }
    }
    if (state.barSetupOpen) BarSetupSheet(state, settings, onSettingsChange, startWithSelection = state.selection.isNotEmpty() && !isDesktopPlatform) { state.barSetupOpen = false }
    if (state.allActionsOpen) AllActionsSheet(state, BarActions(::insertImage, { scope.launch { drawer.open() } }, { systemClipboard.setText(androidx.compose.ui.text.AnnotatedString(it)) })) { state.closeAllActions() }
    if (state.fileColorsOpen) FileColorsSheet(state) { state.fileColorsOpen = false }
    if (state.renamingMany) {
        RenameDialog(
            tr("Rename ${state.selection.size} layers — # is the number", "Переименовать ${state.selection.size} — # это номер"), tr("Layer #", "Слой #"),
            onConfirm = { state.renameSelection(it); state.renamingMany = false }, onDismiss = { state.renamingMany = false },
        )
    }
    if (state.stylesOpen) StylesSheet(state) { state.stylesOpen = false }
    state.htmlPreviewId?.let { id -> HtmlPreviewSheet(state, id) { state.htmlPreviewId = null } }
    // (a prototype that plays is left alone)
    MessageLayer(snackbar) { if (state.presenting) Offset.Unspecified else messagesAt }
    NoticeCard(state)
    if (state.versionsOpen) VersionsSheet(state) { state.versionsOpen = false }
    if (state.stepsOpen) StepsSheet(state) { state.stepsOpen = false }
    if (state.findOpen) FindSheet(state, compact = state.canvasSize.width < 840f * state.density) { state.findOpen = false }
    // Dev mode code editor, full screen; keeps showing its last target while it slides away
    var lastCode by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    state.codeEditor?.let { lastCode = it }
    FullScreenPage(state.codeEditor != null, onBack = { state.codeEditor = null }) {
        lastCode?.let { (id, html) -> CodeEditorScreen(state, id, html) { state.codeEditor = null } }
    }
    if (inserting) InsertSheet(state, onInsertImage = ::insertImage, onImportSvg = ::importSvgFile, onPasteSvg = ::pasteSvg) { inserting = false }
    if (actionSheet) ActionSheet(state, onDismiss = { actionSheet = false }, onInsertImage = ::insertImage)
}

/** Floating top chrome: round back button, file pill, undo/redo pill, overflow — all hovering over the canvas. */
@Composable
private fun FloatingTopBar(
    state: EditorState,
    expanded: Boolean,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onPages: () -> Unit,
    onShortcuts: () -> Unit,
    onInsertImage: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        M3EditorTopBar(state, expanded, settings, onSettingsChange, onBack, onRename, onPages, onShortcuts, onInsertImage)
        return
    }
    // M3 Expressive: two floating groups — where you are (back + file/page) and what you can do (undo, redo, more)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f)) {
            FloatingPill(Modifier.align(Alignment.CenterStart)) {
                Spacer(Modifier.width(6.dp))
                val backInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier.size(44.dp).pressScale(backInteraction, 0.9f).clip(CircleShape).background(colors.surfaceContainerHighest)
                        .clickable(interactionSource = backInteraction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onBack() })
                        .semantics { contentDescription = tr("Back to files", "К файлам") },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(22.dp)) }
                Column(
                    Modifier
                        .padding(start = 4.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onPages)
                        .padding(start = 10.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    // Shrinks a little before it would be cut (a very long name still ends in …)
                    app.maket.ui.components.FitText(state.document.name, MaterialTheme.typography.titleSmall, MaterialTheme.colorScheme.onSurface)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(state.page.name, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
        FloatingPill {
            // Same 6 dp inset on every side, so the group's round ends sit concentric with the pill
            Spacer(Modifier.width(6.dp))
            // Undo / redo as one connected pair
            app.maket.ui.components.ConnectedIcons(
                listOfNotNull(
                    app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.Undo, tr("Undo", "Отменить"), enabled = state.canUndo, onHold = { state.stepsOpen = true }, onClick = { state.undo() }),
                    app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.Redo, tr("Redo", "Повторить"), enabled = state.canRedo, onClick = { state.redo() }),
                    if (expanded) app.maket.ui.components.ConnectedIcon(Icons.Outlined.PlayArrow, tr("Play", "Запустить"), onClick = { state.play() }) else null,
                ),
                height = 44.dp, fill = false, itemWidth = 48.dp,
            )
            Spacer(Modifier.width(2.dp))
            Box {
                val moreInteraction = remember { MutableInteractionSource() }
                val slide = app.maket.ui.components.rememberDragMenuState()
                Box(
                    Modifier.size(44.dp).slideToMenu(slide, open = { more = true }, close = { more = false }).pressScale(moreInteraction, 0.9f).clip(CircleShape)
                        .background(if (more) colors.secondaryContainer else Color.Transparent)
                        .clickable(interactionSource = moreInteraction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); more = true })
                        .semantics { contentDescription = tr("More", "Ещё") },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.MoreVert, null, Modifier.size(22.dp)) }
                DropdownMenu(
                    expanded = more, onDismissRequest = { more = false }, segmented = true, offset = DpOffset(0.dp, 6.dp),
                ) {
                    app.maket.ui.components.DragMenuScope(slide) {
                        EditorOverflowPages(state, expanded, settings, onSettingsChange, onRename, onPages, onShortcuts, onInsertImage) { more = false }
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
        }
    }
}

@Composable
private fun FloatingPill(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    // Same tone and lift as the floating toolbar at the bottom, so top and bottom read as one set over the canvas
    // Floating toolbar surface (surface container, level-3 shadow), 56 dp so the file name keeps its room
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp, modifier = modifier.height(56.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

/**
 * Material 3 small top app bar for the editor: 64 dp under the status bar, edge to edge, in the chrome tone with a
 * low shadow. Navigation icon, the file (and page, which opens the pages), then undo · redo · overflow as standard
 * icon buttons. The overflow is a plain M3 menu.
 */
@Composable
private fun M3EditorTopBar(
    state: EditorState,
    expanded: Boolean,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onPages: () -> Unit,
    onShortcuts: () -> Unit,
    onInsertImage: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var more by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            app.maket.ui.components.Tip(tr("Back to files", "К файлам")) {
                androidx.compose.material3.IconButton(onClick = { Haptics.play(Haptic.CLICK); onBack() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back to files", "К файлам"))
                }
            }
            Column(
                Modifier.weight(1f).padding(start = 4.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onPages)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                // Shrinks a little before it would be cut (a very long name still ends in …)
                    // M3: title medium + body small; Expressive flexible app bar: title large + label medium subtitle
                    app.maket.ui.components.FitText(state.document.name, if (app.maket.ui.theme.isExpressive) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, MaterialTheme.colorScheme.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(state.page.name, style = if (app.maket.ui.theme.isExpressive) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                }
            }
            app.maket.ui.components.Tip(tr("Undo", "Отменить")) {
                val on = state.canUndo
                Box(Modifier.size(48.dp).clip(CircleShape).onRightClick { state.stepsOpen = true }.holdClickable(on, null, { state.stepsOpen = true }) { state.undo() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, tr("Undo", "Отменить"), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (on) 1f else 0.38f))
                }
            }
            app.maket.ui.components.Tip(tr("Redo", "Повторить")) {
                androidx.compose.material3.IconButton(onClick = { state.redo() }, enabled = state.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, tr("Redo", "Повторить")) }
            }
            if (expanded) app.maket.ui.components.Tip(tr("Play", "Запустить")) {
                androidx.compose.material3.IconButton(onClick = { state.play() }) { Icon(Icons.Outlined.PlayArrow, tr("Play", "Запустить")) }
            }
            Box {
                val slide = app.maket.ui.components.rememberDragMenuState()
                androidx.compose.material3.IconButton(
                    onClick = { Haptics.play(Haptic.CLICK); more = true },
                    modifier = Modifier.slideToMenu(slide, open = { more = true }, close = { more = false }),
                ) { Icon(Icons.Outlined.MoreVert, tr("More", "Ещё")) }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    app.maket.ui.components.DragMenuScope(slide) {
                        EditorOverflowPages(state, expanded, settings, onSettingsChange, onRename, onPages, onShortcuts, onInsertImage) { more = false }
                    }
                }
            }
        }
    }
}

/**
 * The editor's ⋮ menu (both designs): short pages — the everyday things, then Zoom, File and Canvas settings one level
 * down — with "Find a command" on top for everything else.
 */
@Composable
private fun EditorOverflowPages(
    state: EditorState,
    expanded: Boolean,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onRename: () -> Unit,
    onPages: () -> Unit,
    onShortcuts: () -> Unit,
    onInsertImage: () -> Unit,
    close: () -> Unit,
) {
    fun act(a: () -> Unit): () -> Unit = { Haptics.play(Haptic.CLICK); close(); a() }
    var page by remember { mutableStateOf(0) }
    val e = app.maket.ui.theme.isExpressive
    // Expressive: the groups are separate cards (the gap parts them); Material 3: one sheet with dividers
    @Composable fun part(first: Boolean, last: Boolean, rows: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
        app.maket.ui.components.MenuGroup(first, last, rows)
        if (!e && !last) MenuDivider()
    }
    MenuPages(page, Modifier.width(280.dp), clip = !e) { p ->
        if (e && p == 0) {
            // Expressive: Play is the menu's hero button, the prototype beside it; then search as a field and the two
            // pages as list items with their shapes
            part(first = true, last = false) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeroPlay(Modifier.weight(1f), act { state.play() })
                    HeroSide(
                        if (state.prototypeMode) Icons.Outlined.Edit else Icons.Outlined.TouchApp,
                        if (state.prototypeMode) tr("Back to design", "Вернуться к дизайну") else tr("Prototype", "Прототип"),
                        act { state.setPrototypeMode(!state.prototypeMode) },
                    )
                }
            }
            part(first = false, last = false) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth().height(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .slideTarget("find", onPick = act { state.quickActionsOpen = true }).clickable(onClick = act { state.quickActionsOpen = true }).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(tr("Find a command", "Найти команду"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                    Shortcut("Ctrl+/")
                }
            }
            part(first = false, last = true) {
                val c = MaterialTheme.colorScheme
                ShapedMenuRow(Icons.Outlined.Animation, tr("Motion", "Моушен"), tr("Timeline, keys, animations", "Таймлайн, ключи, анимации"), app.maket.ui.components.UiShapes.Flower, c.tertiaryContainer, c.onTertiaryContainer) { close(); state.motion.toggle() }
                ShapedMenuRow(Icons.Outlined.Extension, tr("Plugins", "Плагины"), tr("Run, add, make your own", "Запустить, добавить, создать"), app.maket.ui.components.UiShapes.Cookie4, c.primaryContainer, c.onPrimaryContainer) { close(); state.plugins.show() }
                ShapedMenuRow(Icons.Outlined.Description, tr("File", "Файл"), tr("Name, versions, variations", "Имя, версии, вариации"), app.maket.ui.components.UiShapes.Cookie9, c.secondaryContainer, c.onSecondaryContainer) { page = 2 }
                ShapedMenuRow(Icons.Outlined.Settings, tr("Canvas settings", "Настройки холста"), tr("Snapping, bottom bar, tips", "Магнит, нижняя панель"), app.maket.ui.components.UiShapes.Flower, c.tertiaryContainer, c.onTertiaryContainer) { page = 3 }
            }
        } else when (p) {
            0 -> {
                // Find any command or setting by name (the palette, on every device)
                part(first = true, last = false) {
                    MenuRow(Icons.Outlined.Search, tr("Find a command…", "Найти команду…"), onClick = act { state.quickActionsOpen = true }) { Shortcut("Ctrl+/") }
                }
                part(first = false, last = false) {
                    MenuRow(Icons.Outlined.PlayArrow, tr("Play", "Запустить"), onClick = act { state.play() }) { Shortcut("Ctrl+Alt+↵") }
                    MenuRow(
                        Icons.Outlined.TouchApp,
                        if (state.prototypeMode) tr("Back to design", "Вернуться к дизайну") else tr("Prototype", "Прототип"),
                        onClick = act { state.setPrototypeMode(!state.prototypeMode) },
                    ) { Shortcut(if (state.prototypeMode) "Alt+8" else "Alt+9") }
                    MenuRow(Icons.Outlined.Animation, if (state.motion.on) tr("Close the timeline", "Закрыть таймлайн") else tr("Motion", "Моушен"), onClick = act { state.motion.toggle() }) { Shortcut("Alt+0") }
                }
                // Layers, components and zoom have their own buttons over the canvas in the Expressive design
                if (!e) part(first = false, last = false) {
                    if (!expanded) {
                        MenuRow(MaketIcons.Layers, tr("Layers & pages", "Слои и страницы"), onClick = act { onPages() })
                        MenuRow(MaketIcons.Components, tr("Components", "Компоненты"), onClick = act { state.libraryOpen = true; state.dockOpen = false })
                    }
                    SubmenuRow(Icons.Outlined.ZoomIn, tr("Zoom", "Масштаб"), "${(state.scale * 100).roundToInt()}%") { page = 1 }
                }
                part(first = false, last = true) {
                    MenuRow(Icons.Outlined.Extension, tr("Plugins…", "Плагины…"), onClick = act { state.plugins.show() })
                    SubmenuRow(Icons.Outlined.Description, tr("File", "Файл")) { page = 2 }
                    SubmenuRow(Icons.Outlined.Settings, tr("Canvas settings", "Настройки холста")) { page = 3 }
                }
            }
            1 -> {
                part(first = true, last = false) { SubmenuBack(tr("Zoom", "Масштаб")) { page = 0 } }
                part(first = false, last = true) {
                    MenuRow(Icons.Outlined.Add, tr("Zoom in", "Увеличить"), onClick = { state.zoomByAnimated(1.5f) })
                    MenuRow(Icons.Outlined.Remove, tr("Zoom out", "Уменьшить"), onClick = { state.zoomByAnimated(1 / 1.5f) })
                    MenuRow(MaketIcons.Size, tr("Zoom to fit", "Показать всё"), onClick = act { state.zoomToFit() })
                    if (state.selection.isNotEmpty()) MenuRow(Icons.Outlined.CenterFocusStrong, tr("Zoom to selection", "К выделенному"), onClick = act { state.zoomToSelection() })
                    MenuRow(Icons.Outlined.FitScreen, "100%", onClick = act { state.zoomTo100() })
                }
            }
            2 -> {
                // Three kinds of things, two gaps: the file itself · what to put in it and find there · its other looks and its past
                part(first = true, last = false) {
                    SubmenuBack(tr("File", "Файл")) { page = 0 }
                    if (!e) MenuDivider()
                    MenuRow(Icons.Outlined.Edit, tr("Rename", "Переименовать"), onClick = act { onRename() })
                    MenuRow(Icons.Outlined.Share, tr("Share file", "Поделиться файлом"), onClick = act { state.finishTextEditing(); kotlinx.coroutines.MainScope().launch { app.maket.ui.home.shareDesign(state.document) } })
                    MenuRow(Icons.Outlined.UploadFile, tr("For Figma (.fig)", "Для Figma (.fig)"), onClick = act { state.finishTextEditing(); app.maket.ui.home.sendFig(state.document) })
                }
                part(first = false, last = false) {
                    MenuRow(MaketIcons.Image, tr("Place image", "Вставить картинку"), onClick = act { onInsertImage() })
                    MenuRow(Icons.Outlined.Movie, tr("Place video", "Вставить видео"), onClick = act { state.pickVideo?.invoke(null) })
                    MenuRow(Icons.Outlined.SelectAll, tr("Select all", "Выделить всё"), onClick = act { state.selectAll() })
                    MenuRow(Icons.Outlined.FindReplace, tr("Find and replace", "Найти и заменить"), onClick = act { state.findOpen = true }) { Shortcut("Ctrl+F") }
                }
                part(first = false, last = true) {
                    MenuRow(Icons.Outlined.Contrast, tr("Variations", "Вариации"), onClick = act { state.variationsOpen = true })
                    MenuRow(Icons.Outlined.History, tr("Version history", "История версий"), onClick = act { state.versionsOpen = true })
                    MenuRow(Icons.Outlined.FormatListBulleted, tr("Action history", "История действий"), onClick = act { state.stepsOpen = true })
                    if (isDesktopPlatform) MenuRow(Icons.Outlined.Keyboard, tr("Keyboard shortcuts", "Горячие клавиши"), onClick = act { onShortcuts() })
                }
            }
            else -> {
                part(first = true, last = false) {
                    SubmenuBack(tr("Canvas settings", "Настройки холста")) { page = 0 }
                    if (!e) MenuDivider()
                    SwitchItem(tr("Select several", "Выбрать несколько"), state.multiSelect) { state.multiSelect = it; if (it) close() }
                    SwitchItem(tr("Snap to pixels", "Привязка к пикселям"), settings.snapToPixels) { onSettingsChange(settings.copy(snapToPixels = it)) }
                    SwitchItem(tr("Magnet (snapping)", "Магнит"), settings.smartGuides) { onSettingsChange(settings.copy(smartGuides = it)) }
                    SwitchItem(tr("Frame names", "Названия фреймов"), settings.showFrameNames) { onSettingsChange(settings.copy(showFrameNames = it)) }
                    SwitchItem(tr("Dev mode", "Режим разработчика"), state.devMode) { v ->
                        state.devMode = v
                        if (v) { state.dockSection = Section.CODE; if (state.selection.isNotEmpty()) state.dockOpen = true }
                    }
                    SwitchItem(tr("Tips", "Подсказки"), settings.showHints) { onSettingsChange(settings.copy(showHints = it)) }
                }
                part(first = false, last = true) {
                    MenuRow(Icons.Outlined.Tune, tr("Set up the bottom bar", "Настроить нижнюю панель"), onClick = act { state.barSetupOpen = true })
                }
            }
        }
    }
}

/** The menu's hero: a tall primary button whose icon sits in a cookie; pressed, its corners tighten and the cookie turns. */
@Composable
private fun HeroPlay(modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val r by androidx.compose.animation.core.animateDpAsState(if (pressed) 16.dp else 32.dp, Motion.fastSpatial(), label = "hero")
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(r)).background(c.primary)
            .slideTarget("play", onPick = onClick).clickable(interactionSource = source, indication = ripple(), onClick = onClick)
            .padding(start = 10.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        app.maket.ui.components.ShapeAvatar(app.maket.ui.components.UiShapes.Cookie9, c.onPrimary, pressed, size = 44.dp) {
            Icon(androidx.compose.material.icons.Icons.Filled.PlayArrow, null, Modifier.size(26.dp), tint = c.primary)
        }
        Spacer(Modifier.width(12.dp))
        app.maket.ui.components.FitText(tr("Play", "Запустить"), MaterialTheme.typography.titleMedium, c.onPrimary, Modifier.weight(1f))
    }
}

/** The hero's neighbour: a tonal square that rounds out while pressed. */
@Composable
private fun HeroSide(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val r by androidx.compose.animation.core.animateDpAsState(if (pressed) 32.dp else 20.dp, Motion.fastSpatial(), label = "side")
    app.maket.ui.components.Tip(label) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(r)).background(c.tertiaryContainer)
                .slideTarget(label, onPick = onClick).clickable(interactionSource = source, indication = ripple(), onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(26.dp), tint = c.onTertiaryContainer) }
    }
}

/** A page of the menu as an Expressive list item: its icon in a shape that rounds out under the finger, name and a line. */
@Composable
private fun ShapedMenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, line: String, shape: (Float) -> Float, box: Color, ink: Color, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val open = { Haptics.play(Haptic.TICK); onOpen() }
    Row(
        Modifier.fillMaxWidth().menuItemInset().slideTarget(label, opensPage = true, onPick = open).clickable(interactionSource = source, indication = ripple(), onClick = open)
            .heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        app.maket.ui.components.ShapeAvatar(shape, box, pressed, size = 44.dp) { Icon(icon, null, Modifier.size(22.dp), tint = ink) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            Text(line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.onSurfaceVariant)
    }
}

@Composable
private fun MenuHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
    )
}


/** A setting in a menu: its name and a switch; the whole row flips it, the menu stays open. */
@Composable
private fun SwitchItem(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val e = app.maket.ui.theme.isExpressive
    Row(
        Modifier.fillMaxWidth().menuItemInset().slideTarget(label) { onChange(!checked) }
            .toggleable(checked, role = androidx.compose.ui.semantics.Role.Switch) { app.maket.ui.components.toggleHaptic(it); onChange(it) }
            .heightIn(min = 48.dp).padding(start = 12.dp, end = if (e) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = if (e) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        app.maket.ui.components.AppSwitch(checked, null, shown = true)
    }
}

/**
 * Pages of one menu (an M3 menu with nested items): the new page slides in from the side it was entered from
 * (shared axis X) while the menu's height follows without a bounce.
 */
@Composable
internal fun MenuPages(page: Int, modifier: Modifier = Modifier, clip: Boolean = true, content: @Composable androidx.compose.foundation.layout.ColumnScope.(Int) -> Unit) {
    androidx.compose.animation.AnimatedContent(
        page,
        transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(210, delayMillis = 90)) +
                androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f))) { dir * it / 8 })
                .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90)) +
                    androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f))) { -dir * it / 8 })
                .using(androidx.compose.animation.SizeTransform(clip = clip) { _, _ ->
                    androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 650f, visibilityThreshold = androidx.compose.ui.unit.IntSize.VisibilityThreshold)
                })
        },
        label = "menu-pages",
        modifier = modifier,
    ) { p -> Column(Modifier.fillMaxWidth()) { content(p) } }
}

/** A menu item that opens a nested page: its current value (if any) and a chevron at the end. */
@Composable
internal fun SubmenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String? = null, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    MenuRow(icon, label, onClick = { Haptics.play(Haptic.TICK); onOpen() }, opensPage = true) {
        if (value != null) Text(value, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(if (app.maket.ui.theme.isExpressive) 20.dp else 24.dp), tint = colors.onSurfaceVariant)
    }
}

/** The first row of a nested menu page: back, with the page's name. */
@Composable
internal fun SubmenuBack(title: String, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().menuItemInset().height(menuItemHeight()).slideTarget("back:$title", opensPage = true, onPick = onBack).clickable { Haptics.play(Haptic.TICK); onBack() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад"), Modifier.size(if (app.maket.ui.theme.isExpressive) 20.dp else 24.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
    }
}

@Composable
internal fun MenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Shortcut(text: String) {
    if (isDesktopPlatform) Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Long-press / "more" menu built from M3 Expressive connected button groups:
 * each row is one family of actions, so the menu reads as a compact grid, not a long list.
 */
@Composable
fun ActionMenu(state: EditorState, compact: Boolean, onDismiss: () -> Unit, onInsertImage: () -> Unit) {
    // While the menu fades out after an action (say, Delete), it keeps showing what it was opened for
    val frozen = app.maket.ui.components.lingering(state.selectedNodes.takeIf { it.isNotEmpty() })
    val hasSel = frozen != null
    val colors = MaterialTheme.colorScheme
    fun act(a: () -> Unit): () -> Unit = { Haptics.play(Haptic.CLICK); onDismiss(); a() }
    Column(Modifier.width(264.dp)) {
        if (!hasSel) {
            val at = state.contextMenuAt
            MenuRow(Icons.Outlined.ContentPaste, tr("Paste here", "Вставить сюда"), onClick = act { if (at != null) state.pasteAt(at) else state.paste() }) { Shortcut("Ctrl+V") }
            MenuRow(Icons.Outlined.SelectAll, tr("Select all", "Выделить всё"), onClick = act { state.selectAll() })
            MenuRow(MaketIcons.Image, tr("Place image", "Картинка"), onClick = act { onInsertImage() })
            MenuRow(Icons.Outlined.Movie, tr("Place video", "Видео"), onClick = act { state.pickVideo?.invoke(null) })
            MenuRow(MaketIcons.Size, tr("Fit all", "Показать всё"), onClick = act { state.zoomToFit() })
            if (state.nodes.any { !it.visible }) MenuRow(Icons.Outlined.Visibility, tr("Show hidden layers", "Показать скрытые слои"), onClick = act { state.showAllLayers() })
            if (state.nodes.any { it.locked }) MenuRow(Icons.Outlined.LockOpen, tr("Unlock all", "Разблокировать всё"), onClick = act { state.unlockAllLayers() })
            MenuRow(Icons.Outlined.Search, tr("Find a command…", "Найти команду…"), onClick = act { state.quickActionsOpen = true }) { Shortcut("Ctrl+/") }
            return@Column
        }
        val sel = frozen ?: emptyList()
        val single = sel.singleOrNull()
        val hidden = sel.all { !it.visible }
        // Two short pages instead of one long list: the everyday actions, and "More" for the rest
        var more by remember { mutableStateOf(false) }
        androidx.compose.animation.AnimatedContent(
            more,
            // Fade through with a short slide; the height follows with a soft spring (no bounce)
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(170, delayMillis = 70)) +
                    androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(240, delayMillis = 30, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { dir * it / 10 })
                    .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(80)) +
                        androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(120)) { -dir * it / 14 })
                    .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ ->
                        androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 650f, visibilityThreshold = androidx.compose.ui.unit.IntSize.VisibilityThreshold)
                    })
            },
            label = "menu-page",
        ) { page ->
        Column(Modifier.fillMaxWidth()) {
        if (!page) {
            // The everyday actions as one row of buttons (hold one to see what it does)
            app.maket.ui.components.ConnectedIcons(listOf(
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.ContentCopy, tr("Copy", "Копировать"), onClick = act { state.copy() }),
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.ContentPaste, tr("Paste", "Вставить"), onClick = act { state.paste() }),
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.LibraryAdd, tr("Duplicate", "Дублировать"), onClick = act { state.duplicate() }),
                app.maket.ui.components.ConnectedIcon(if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (hidden) tr("Show", "Показать") else tr("Hide", "Скрыть"), onClick = act { state.toggleVisible() }),
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.Delete, tr("Delete", "Удалить"), danger = true, onClick = act { state.deleteSelection() }),
            ), Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), height = 48.dp)
            app.maket.ui.components.MenuLine()
            // Structure as plain rows (the rarer ones live under "More")
            val canUngroup = sel.any { it.type == NodeType.GROUP || (it.type == NodeType.FRAME && state.nodes.any { c -> c.parentId == it.id }) }
            val ungroup = canUngroup && sel.size == 1
            if (ungroup) MenuRow(Icons.Outlined.LayersClear, tr("Ungroup", "Разгруппировать"), onClick = act { state.ungroup() }) { Shortcut("Ctrl+⇧+G") }
            else MenuRow(MaketIcons.Group, tr("Group", "Сгруппировать"), onClick = act { state.group() }) { Shortcut("Ctrl+G") }
            if (single?.layout == null || single.layout.direction == app.maket.model.LayoutDirection.NONE)
                MenuRow(Icons.Outlined.ViewAgenda, tr("Auto layout", "Автолэйаут"), onClick = act { state.addAutoLayout() }) { Shortcut("⇧A") }
            if (compact) MenuRow(Icons.Outlined.Tune, tr("Properties", "Свойства"), onClick = act { state.openProperties() })
            // Code is for developers: shown in developer mode only
            if (single != null && state.devMode) {
                val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                MenuRow(Icons.Outlined.Code, tr("Copy as code", "Копировать как код"), onClick = act {
                    clip.setText(androidx.compose.ui.text.AnnotatedString(state.composeFor(single.id)))
                    state.toast(tr("Jetpack Compose copied", "Код Jetpack Compose скопирован"))
                }) {
                    app.maket.ui.components.ConnectedIcons(listOf(
                        app.maket.ui.components.ConnectedIcon(Icons.Outlined.DataObject, "XML", onClick = act {
                            clip.setText(androidx.compose.ui.text.AnnotatedString(state.xmlLayoutFor(single.id)))
                            state.toast(tr("Android XML copied", "Android XML скопирован"))
                        }),
                        app.maket.ui.components.ConnectedIcon(Icons.Outlined.Css, "CSS", onClick = act {
                            clip.setText(androidx.compose.ui.text.AnnotatedString(single.cssSnippet()))
                            state.toast(tr("CSS copied", "CSS скопирован"))
                        }),
                    ), height = 36.dp, fill = false, itemWidth = 42.dp)
                }
            }
            if (single != null && single.libKey == null) {
                val multi = single.type == NodeType.PATH && single.segs.isNotEmpty() && single.segs.contours().size > 1
                if (multi) MenuRow(Icons.Outlined.CallSplit, tr("Split contours", "Разделить контуры"), onClick = act { state.splitContours() })
                else if (single.type in setOf(NodeType.PATH, NodeType.LINE, NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR)) {
                    MenuRow(MaketIcons.Vector, tr("Edit points", "Редактировать точки"), onClick = act { state.startPointEditing(single.id) })
                }
            }
            if (remember { state.canRepeat() }) MenuRow(Icons.Outlined.Replay, tr("Repeat last action", "Повторить действие"), onClick = act { state.repeatLast() }) { Shortcut("F4") }
            // Styles: the row opens the styles panel; the two buttons copy and paste a look between layers
            MenuRow(Icons.Outlined.Palette, tr("Styles", "Стили"), onClick = act { state.stylesOpen = true }) {
                app.maket.ui.components.ConnectedIcons(listOf(
                    app.maket.ui.components.ConnectedIcon(Icons.Outlined.ContentCopy, tr("Copy style", "Копировать стиль"), onClick = act { state.copyStyle() }),
                    app.maket.ui.components.ConnectedIcon(Icons.Outlined.ContentPaste, tr("Paste style", "Вставить стиль"), enabled = state.styleSource != null, onClick = act { state.pasteStyle() }),
                ), height = 36.dp, fill = false, itemWidth = 42.dp)
            }
            app.maket.ui.components.MenuLine()
            MenuRow(Icons.Outlined.MoreHoriz, tr("More", "Ещё"), onClick = { Haptics.play(Haptic.TICK); more = true }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            }
        } else {
            MenuRow(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад"), onClick = { Haptics.play(Haptic.TICK); more = false })
            app.maket.ui.components.MenuLine()
            if (single != null) MenuRow(Icons.Outlined.Edit, tr("Rename", "Переименовать"), onClick = act { state.renamingId = single.id })
            else MenuRow(Icons.Outlined.Edit, tr("Rename all…", "Переименовать все…"), onClick = act { state.renamingMany = true })
            MenuRow(MaketIcons.Components, tr("Create component", "Создать компонент"), onClick = act { state.createComponent() })
            if (single != null) {
                if (single.liveOf.isNullOrEmpty()) MenuRow(MaketIcons.Frame, tr("Live copy", "Живая копия"), onClick = act { state.addLiveCopy() })
                else MenuRow(MaketIcons.Frame, tr("Go to the original", "Перейти к оригиналу"), onClick = act { state.showLiveSource(single) })
            }
            MenuRow(Icons.Outlined.CropFree, tr("Wrap in frame", "Обернуть во фрейм"), onClick = act { state.wrapInFrame() }) { Shortcut("Ctrl+Alt+G") }
            MenuRow(Icons.Outlined.SwapVert, tr("Make scrollable", "Сделать прокручиваемым"), onClick = act { state.makeScrollable() })
            if (sel.any { it.parentId != null }) MenuRow(Icons.Outlined.Logout, tr("Move out of frame", "Вынести из фрейма"), onClick = act { state.moveOutOfParent() })
            app.maket.ui.components.MenuLine()
            if (sel.size >= 2) {
                // All four booleans in one row
                MenuRow(MaketIcons.BoolUnion, tr("Boolean", "Булевы")) {
                    app.maket.ui.components.ConnectedIcons(listOf(
                        app.maket.ui.components.ConnectedIcon(MaketIcons.BoolUnion, tr("Union", "Объединение"), onClick = act { state.booleanOp(app.maket.model.BoolOp.UNION) }),
                        app.maket.ui.components.ConnectedIcon(MaketIcons.BoolSubtract, tr("Subtract", "Вычитание"), onClick = act { state.booleanOp(app.maket.model.BoolOp.SUBTRACT) }),
                        app.maket.ui.components.ConnectedIcon(MaketIcons.BoolIntersect, tr("Intersect", "Пересечение"), onClick = act { state.booleanOp(app.maket.model.BoolOp.INTERSECT) }),
                        app.maket.ui.components.ConnectedIcon(MaketIcons.BoolExclude, tr("Exclude", "Исключение"), onClick = act { state.booleanOp(app.maket.model.BoolOp.EXCLUDE) }),
                    ), height = 34.dp, fill = false, itemWidth = 34.dp)
                }
            }
            val shapes = sel.any { it.type != NodeType.GROUP && it.type != NodeType.IMAGE } || sel.any { it.isContainer }
            // Flatten, with Mask beside it (the bottom layer clips the ones above)
            if (shapes) MenuRow(MaketIcons.Vector, tr("Flatten", "Сделать вектором"), onClick = act { state.flatten() }) {
                app.maket.ui.components.ConnectedIcons(listOf(
                    app.maket.ui.components.ConnectedIcon(MaketIcons.Mask, tr("Use as mask  Ctrl+Alt+M", "Использовать как маску  Ctrl+Alt+M"), onClick = act { state.useAsMask() }),
                ), height = 36.dp, fill = false, itemWidth = 42.dp)
            }
            if (sel.any { n -> n.strokes.any { it.visible && it.width > 0f } }) {
                MenuRow(Icons.Outlined.BorderOuter, tr("Outline stroke", "Обводку в контур"), onClick = act { state.outlineStroke() })
            }
            if (sel.any { it.type == NodeType.TEXT } && !sel.all { it.type == NodeType.TEXT }) {
                MenuRow(Icons.Outlined.TextFields, tr("Text to vector", "Текст в вектор"), onClick = act { state.textToVector() })
            }
            if (sel.any { it.type != NodeType.GROUP && it.type != NodeType.IMAGE }) {
                MenuRow(Icons.Outlined.SwapHoriz, tr("Swap fill and stroke", "Заливка вместо обводки"), onClick = act { state.swapFillAndStroke() }) { Shortcut("⇧X") }
            }
            if (sel.all { it.parentId != null }) {
                val fixed = sel.all { it.fixedSize }
                MenuRow(Icons.Outlined.PhotoSizeSelectSmall, tr("Fixed size in group", "Фикс. размер в группе"), onClick = { state.toggleFixedSize() }) {
                    androidx.compose.material3.Switch(fixed, { state.toggleFixedSize() }, Modifier.scale(0.8f))
                }
            }
            if (single != null && state.canTakeImageFill(single)) {
                MenuRow(MaketIcons.Image, tr("Fill with photo", "Заливка фото"), onClick = act { state.requestImageFill(single.id) })
            }
            if (single != null) MenuRow(Icons.Outlined.AutoAwesomeMotion, tr("Select matching", "Выделить похожие"), onClick = act { state.selectMatching() })
        }
        }
        }
    }
}

/** Round tonal button for the quick row at the top of a menu. */
@Composable
internal fun QuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String,
    container: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    content: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Box(
        // Expressive: a tonal squircle; Material 3: a standard icon button (round state layer, no container)
        Modifier.size(if (app.maket.ui.theme.isExpressive) 44.dp else 40.dp)
            .clip(if (app.maket.ui.theme.isExpressive) RoundedCornerShape(16.dp) else CircleShape)
            .background(if (app.maket.ui.theme.isExpressive) container else androidx.compose.ui.graphics.Color.Transparent).clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(if (app.maket.ui.theme.isExpressive) 20.dp else 24.dp), tint = if (app.maket.ui.theme.isExpressive) content else MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** A 44 dp menu row; [trailing] holds inline icon buttons instead of making the row clickable. */
@Composable
internal fun MenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: (() -> Unit)? = null,
    opensPage: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    // M3 menu item: 48 dp, 12 dp in, a 24 dp leading icon, 12 dp to the label. Expressive: 44 dp, rounded, 20 dp icon
    Row(
        Modifier.fillMaxWidth().menuItemInset().heightIn(min = menuItemHeight())
            .then(if (onClick != null) Modifier.slideTarget(label, opensPage = opensPage, onPick = onClick).clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(if (e) 20.dp else 24.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(label, style = if (e) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge, maxLines = 2, modifier = Modifier.weight(1f))
        trailing?.invoke(this)
    }
}

@Composable
internal fun InlineIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface) }
}

/** Floating bar for the shape builder session. */
@Composable
private fun ShapeBuilderBar(state: EditorState) {
    val sb = app.maket.ui.components.lingering(state.shapeBuilder)
    val colors = MaterialTheme.colorScheme
    Surface(shape = app.maket.ui.theme.floatingCardShape(), color = app.maket.ui.theme.chromeColor(), shadowElevation = 4.dp) {
        Column(Modifier.padding(vertical = 12.dp).widthIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                when {
                    sb == null -> ""
                    sb.selected.isEmpty() -> if (app.maket.ui.Tips.enabled) tr("Tap pieces to select them", "Нажимайте на части, чтобы выбрать") else tr("Shape builder", "Конструктор фигур")
                    else -> tr("Selected: ${sb.selected.size}", "Выбрано: ${sb.selected.size}")
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            ConnectedActions(listOf(
                Triple(MaketIcons.BoolUnion, tr("Merge", "Слить")) { state.shapeBuilderMerge() },
                Triple(Icons.Outlined.Delete, tr("Remove", "Убрать")) { state.shapeBuilderRemove() },
                Triple(Icons.Outlined.Close, tr("Cancel", "Отмена")) { state.shapeBuilderCancel() },
                Triple(Icons.Outlined.Check, tr("Apply", "Готово")) { state.shapeBuilderApply() },
            ))
        }
    }
}

/**
 * Card above the bar while editing points: what to do next, and for the chosen point its type,
 * exact position and corner radius. It grows and shrinks smoothly as a point is picked or dropped.
 */
@Composable
private fun PointEditBar(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    val n = app.maket.ui.components.lingering(state.editingPathId)?.let { state.nodeMap[it] } ?: return
    val i = state.editingPoint?.takeIf { it in n.points.indices }
    val pen = state.tool == Tool.PEN
    // Expressive: editing points is its own mode — a vibrant toolbar in secondary container
    val pe = app.maket.ui.theme.isExpressive
    Surface(shape = app.maket.ui.theme.floatingCardShape(), color = if (pe) MaterialTheme.colorScheme.secondaryContainer else app.maket.ui.theme.chromeColor(), contentColor = if (pe) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface, shadowElevation = if (pe) 6.dp else 4.dp) {
        Column(
            Modifier.widthIn(max = 520.dp).animateContentSize(Motion.intSizeSmooth).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        pen && n.points.size < 2 -> tr("Tap to place points, drag to pull out a curve", "Ставьте точки; потяните — получится кривая")
                        pen && !n.closed -> tr("Tap the first point to close the shape", "Нажмите на первую точку, чтобы замкнуть")
                        state.pickedPoints().size > 1 -> tr("${state.pickedPoints().size} points picked — drag any of them", "Выбрано точек: ${state.pickedPoints().size} — тяните любую")
                        i != null -> tr("Point ${i + 1} of ${n.points.size}", "Точка ${i + 1} из ${n.points.size}")
                        !app.maket.ui.Tips.enabled -> tr("Points", "Точки")
                        else -> tr("Tap a point or a side · hold to pick several · drag a midpoint to add one", "Тап — точка или сторона · удерживайте — выбрать несколько · середина — новая точка")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                )
            }
            if (i != null) {
                val p = n.points[i]
                app.maket.ui.components.ConnectedToggle(
                    listOf(tr("Corner", "Угол"), tr("Smooth", "Плавная"), tr("Free", "Свободная")), p.m.coerceIn(0, 2),
                    { state.setPickedPointsMode(it) }, Modifier.padding(horizontal = 16.dp), height = 40.dp,
                )
                val wp = n.worldPoints()[i]
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    app.maket.ui.components.NumberField("X", wp.x, { v -> state.setPointPosition(i, v, null) }, Modifier.weight(1f))
                    app.maket.ui.components.NumberField("Y", wp.y, { v -> state.setPointPosition(i, null, v) }, Modifier.weight(1f))
                    app.maket.ui.components.NumberField(
                        "R", if (p.r >= 0f) p.r else n.cornerRadius, { v -> state.setPointRadius(i, v, "pt-r$i") },
                        Modifier.weight(1f), min = 0f, enabled = p.m == 0,
                    )
                }
            }
        }
    }
}

/**
 * Messages of the editor, over everything. They stand above the bottom bar; when a sheet or the properties come up they rise
 * with its top edge, and under a sheet that fills the screen they are at the top.
 */
@Composable
private fun MessageLayer(snackbar: SnackbarHostState, at: () -> Offset) = app.maket.ui.components.HostOverlay {
    val covers = app.maket.ui.components.LocalSheetHost.current?.covers
    val status = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var origin by remember { mutableStateOf(Offset.Zero) }
    androidx.compose.ui.layout.Layout(
        content = { SwipeableSnackbarHost(snackbar) },
        modifier = Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() },
    ) { parts, c ->
        val p = parts.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
        layout(c.maxWidth, c.maxHeight) {
            val home = at()
            if (home.isUnspecified) return@layout
            val gap = 12.dp.toPx()
            val floor = minOf(home.y, covers?.values?.minOrNull() ?: Float.MAX_VALUE) - origin.y - gap
            p.forEach {
                it.place(
                    (home.x - origin.x - it.width / 2f).roundToInt().coerceIn(0, (c.maxWidth - it.width).coerceAtLeast(0)),
                    (floor - it.height).coerceAtLeast((status + 8.dp).toPx()).roundToInt(),
                )
            }
        }
    }
}

/** Snackbars can be flicked away sideways. */
@Composable
private fun SwipeableSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier) { data ->
        val dismissState = androidx.compose.material3.rememberSwipeToDismissBoxState(
            confirmValueChange = { v ->
                if (v != androidx.compose.material3.SwipeToDismissBoxValue.Settled) data.dismiss()
                true
            },
        )
        androidx.compose.material3.SwipeToDismissBox(state = dismissState, backgroundContent = {}) {
            CompactSnackbar(data)
        }
    }
}

@Composable
private fun HintCard(expanded: Boolean, onDismiss: () -> Unit) {
    Surface(shape = app.maket.ui.theme.floatingCardShape(), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp, end = 12.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Lightbulb, null, Modifier.padding(top = 2.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (isDesktopPlatform && expanded)
                        tr(
                            "Scroll to pan, Ctrl + scroll to zoom, hold Space or the middle button to drag the canvas. Right-click for actions.",
                            "Колесо — прокрутка, Ctrl + колесо — масштаб, пробел или средняя кнопка — двигать холст. Правая кнопка — меню.",
                        )
                    else
                        tr(
                            "Pinch to zoom, drag with two fingers to move. Two-finger tap undoes. Long press opens actions.",
                            "Щипок — масштаб, два пальца — двигать холст. Касание двумя пальцами — отмена. Долгое нажатие — действия.",
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text(tr("Got it", "Понятно")) }
            }
        }
    }
}

@Composable
private fun EmptyCanvas(state: EditorState) {
    Surface(modifier = Modifier.padding(24.dp).widthIn(max = 400.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(64.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(MaketIcons.Frame, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(tr("Start with a frame", "Начните с фрейма"), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                tr(
                    "A frame is a screen of your design. Add one in a ready-made size, or draw your own with the Frame tool.",
                    "Фрейм — это экран будущего дизайна. Добавьте готовый размер или нарисуйте свой инструментом «Фрейм».",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { val p = app.maket.model.presetNamed("Android Compact"); state.insertPresetFrame(p.w, p.h, p.name) }) { Text(tr("Phone", "Телефон")) }
                OutlinedButton(onClick = { val p = app.maket.model.presetNamed("Desktop"); state.insertPresetFrame(p.w, p.h, p.name) }) { Text(tr("Desktop", "Компьютер")) }
            }
        }
    }
}

@Composable
internal fun ZoomChip(state: EditorState, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(onClick = { open = true }, shape = app.maket.ui.theme.floatingBarShape(), color = app.maket.ui.theme.chromeColor(), shadowElevation = 3.dp, modifier = Modifier.height(48.dp)) {
            Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                app.maket.ui.components.AnimatedCount("${(state.scale * 100).roundToInt()}%", MaterialTheme.typography.labelLarge, androidx.compose.material3.LocalContentColor.current)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            DropdownMenuItem(text = { Text(tr("Zoom in", "Увеличить")) }, trailingIcon = { Shortcut("+") }, onClick = { state.zoomByAnimated(1.5f) })
            DropdownMenuItem(text = { Text(tr("Zoom out", "Уменьшить")) }, trailingIcon = { Shortcut("−") }, onClick = { state.zoomByAnimated(1 / 1.5f) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(tr("Zoom to fit", "Показать всё")) }, trailingIcon = { Shortcut("Shift+1") }, onClick = { open = false; state.zoomToFit() })
            DropdownMenuItem(text = { Text(tr("Zoom to selection", "К выделенному")) }, trailingIcon = { Shortcut("Shift+2") }, onClick = { open = false; state.zoomToSelection() })
            DropdownMenuItem(text = { Text("100%") }, trailingIcon = { Shortcut("Shift+0") }, onClick = { open = false; state.zoomTo100() })
        }
    }
}

@Composable
private fun ShortcutsDialog(onDismiss: () -> Unit) {
    ModalMark(onDismiss)
    val rows = listOf(
        "V" to tr("Move", "Выделение"), "H" to tr("Hand", "Рука"), "F / A" to tr("Frame", "Фрейм"),
        "Ctrl+Y / F4" to tr("Repeat the last action on another layer", "Повторить действие на другом слое"),
        "Ctrl+F" to tr("Find and replace", "Найти и заменить"),
        "Ctrl+Alt+P" to tr("The last plugin again (with Shift: all plugins)", "Последний плагин ещё раз (с Shift — все плагины)"),
        "R" to tr("Rectangle", "Прямоугольник"), "O" to tr("Ellipse", "Эллипс"), "L" to tr("Line", "Линия"),
        "Shift+L" to tr("Arrow", "Стрелка"), "T" to tr("Text", "Текст"), "P" to tr("Pen", "Перо"), "Shift+P" to tr("Pencil", "Карандаш"),
        "Ctrl+Z / Ctrl+Shift+Z" to tr("Undo / redo", "Отменить / повторить"),
        "Ctrl+C / X / V" to tr("Copy / cut / paste", "Копировать / вырезать / вставить"),
        "Ctrl+D" to tr("Duplicate", "Дублировать"),
        "Shift+X" to tr("Swap fill and stroke", "Заливка вместо обводки"),
        "Alt+A / D" to tr("Align left / right", "Выровнять влево / вправо"),
        "Alt+W / S" to tr("Align top / bottom", "Выровнять вверх / вниз"),
        "Alt+H / V" to tr("Centre horizontally / vertically", "По центру по горизонтали / вертикали"),
        "Tab / Shift+Tab" to tr("Next / previous layer", "Следующий / предыдущий слой"),
        "Ctrl+R" to tr("Rename", "Переименовать"),
        "Ctrl+B" to tr("Bold text", "Жирный текст"),
        "Ctrl+Shift+E" to tr("Export", "Экспорт"),
        "F1" to tr("This list", "Этот список"),
        tr("Right click", "Правая кнопка") to tr("Every action for the layer, like Figma", "Все действия со слоем, как в Figma"),
        "Backspace / Delete" to tr("Delete selection", "Удалить выделенное"),
        "Esc" to tr("Deselect, leave text or points", "Снять выделение, выйти из текста или точек"),
        "Ctrl+Shift+R" to tr("Paste to replace", "Вставить с заменой"),
        "Ctrl+Shift+A" to tr("Select inverse", "Инвертировать выделение"),
        "\\" to tr("Select parent", "Выбрать родителя"),
        tr("Ctrl+arrows (+Shift)", "Ctrl+стрелки (+Shift)") to tr("Resize by 1 (10) px", "Размер на 1 (10) px"),
        "Ctrl+Shift+X" to tr("Strikethrough", "Зачёркнутый"),
        "Alt+, / ." to tr("Letter spacing", "Межбуквенный интервал"),
        "Alt+Shift+, / ." to tr("Line height", "Высота строки"),
        "Alt+Shift+H / V" to tr("Even gaps across / down", "Равные отступы по горизонтали / вертикали"),
        tr("Alt+Shift+drag", "Alt+Shift+перетащить") to tr("Drag out a copy along one axis", "Вытащить копию строго по оси"),
        tr("Alt+Shift while resizing", "Alt+Shift при изменении") to tr("From the centre, keeping the ratio", "От центра, сохраняя пропорции"),
        "Ctrl+/" to tr("Quick actions: find any command", "Быстрые действия: найти любую команду"),
        "Ctrl+Shift+V" to tr("Paste in place", "Вставить на то же место"),
        "Ctrl+Shift+K" to tr("Place image", "Вставить картинку"),
        "I" to tr("Pick colour for the selection", "Пипетка для выделенного"),
        "N / Shift+N" to tr("Next / previous frame", "Следующий / предыдущий фрейм"),
        "Ctrl+I / Ctrl+U" to tr("Italic / underline", "Курсив / подчёркивание"),
        "Ctrl+Shift+> / <" to tr("Bigger / smaller text", "Крупнее / мельче текст"),
        "Ctrl+Alt+L / T / R" to tr("Align text", "Выравнивание текста"),
        "Ctrl+Alt+C / V" to tr("Copy / paste style", "Копировать / вставить стиль"),
        "Ctrl+Shift+H / L" to tr("Hide / lock", "Скрыть / закрепить"),
        tr("Alt (hold)", "Alt (удерживать)") to tr("Distances to the layer under the cursor", "Расстояния до слоя под курсором"),
        tr("Alt+drag", "Alt+перетащить") to tr("Drag out a copy", "Вытащить копию"),
        tr("Double click", "Двойной клик") to tr("Go inside / edit text", "Войти внутрь / править текст"),
        "Ctrl+wheel" to tr("Zoom", "Масштаб"),
        tr("Z + click / drag", "Z + клик / рамка") to tr("Zoom in / to an area", "Приблизить / к области"),
        tr("Right button + drag", "Правая кнопка + вести") to tr("Move the canvas", "Двигать холст"),
        tr("Ctrl + drag", "Ctrl + вести") to tr("Selection box over anything", "Рамка выделения поверх всего"),
        tr("Wheel pressed on a number", "Колёсико нажать на числе") to tr("Drag to change it (Shift ×10, Alt ×0.1)", "Вести — менять (Shift ×10, Alt ×0,1)"),
        tr("Double click on a side", "Двойной клик по стороне") to tr("Size to fit the contents", "Размер по содержимому"),
        tr("Drop a file on the canvas", "Файл перетащить на холст") to tr("Picture, video, SVG", "Картинка, видео, SVG"),
        "Shift+wheel" to tr("Scroll sideways", "Прокрутка вбок"),
        "Space+drag" to tr("Move the canvas", "Двигать холст"),
        tr("Middle button", "Средняя кнопка") to tr("Move the canvas", "Двигать холст"),
        tr("Right click", "Правая кнопка") to tr("Actions for a layer or file", "Действия со слоем или файлом"),
        "Ctrl+G / Ctrl+Shift+G" to tr("Group / ungroup", "Группировать / разгруппировать"),
        "Ctrl+Alt+G" to tr("Frame selection", "Обернуть во фрейм"), "Shift+A" to tr("Auto layout", "Автолэйаут"),
        "Ctrl+[ / ]" to tr("Send backward / forward", "Ниже / выше"),
        tr("Arrows (+Shift)", "Стрелки (+Shift)") to tr("Nudge 1 (10) px", "Сдвиг на 1 (10) px"),
        "Delete" to tr("Delete", "Удалить"), "Enter / Shift+Enter" to tr("Select children / parent", "Внутрь / к родителю"),
        "Shift+1 / 2 / 0" to tr("Fit / selection / 100%", "Всё / выделенное / 100%"),
        tr("Ctrl+scroll, + / −", "Ctrl+колесо, + / −") to tr("Zoom", "Масштаб"),
        tr("Space + drag", "Пробел + мышь") to tr("Pan", "Двигать холст"),
        tr("Shift while dragging", "Shift при перетаскивании") to tr("Keep ratio / axis", "Пропорции / ось"),
        tr("Alt while resizing", "Alt при изменении") to tr("From center", "От центра"),
        tr("Ctrl+click", "Ctrl+клик") to tr("Select inside group", "Внутрь группы"),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Keyboard shortcuts", "Горячие клавиши")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                rows.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(v, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(k, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "Закрыть")) } },
    )
}

private fun setTextAlign(state: EditorState, a: TextAlignment) =
    state.updateSelected("textAlign") { n -> if (n.type == NodeType.TEXT) n.copy(textAlign = a) else n }

/** The keys of the Motion mode, before those of the editor. */
private fun motionShortcut(state: EditorState, e: KeyEvent, key: Key): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val desk = state.motion
    val ctrl = e.isCtrlPressed || e.isMetaPressed; val some = desk.keys.isNotEmpty() || desk.clip != null || desk.sound != null
    when {
        (key == Key.Delete || key == Key.Backspace) && some && !ctrl -> desk.deleteKeys()
        key == Key.Escape && some -> { desk.keys = emptySet(); desk.clip = null }
        key == Key.Escape && desk.playing -> desk.stop()
        ctrl && key == Key.C && some && !e.shiftHeld && !e.altHeld -> desk.copy()
        ctrl && key == Key.V && desk.canPaste && desk.targets().isNotEmpty() && !e.shiftHeld && !e.altHeld -> desk.paste()
        !ctrl && !e.altHeld && (key == Key.Comma || key == Key.Period) -> desk.step(if (key == Key.Period) 1 else -1, e.shiftHeld)
        !ctrl && !e.altHeld && key == Key.MoveHome -> desk.seek(0f)
        !ctrl && !e.altHeld && key == Key.MoveEnd -> desk.seek(desk.line.length)
        !ctrl && !e.altHeld && key == Key.K -> desk.jump(if (e.shiftHeld) -1 else 1)
        else -> return false
    }
    return true
}

private fun handleShortcut(state: EditorState, e: KeyEvent, insertImage: () -> Unit): Boolean {
    val key = app.maket.platform.latinKey(e)
    // A key let go is let go, wherever its press went
    val wasSpace = state.spaceDown
    if (e.type != KeyEventType.KeyDown) when (key) {
        Key.Spacebar -> state.spaceDown = false
        Key.AltLeft, Key.AltRight -> state.altDown = false
        Key.Z -> state.zoomKeyDown = false
    }
    // Typing — on the canvas, in a dialog, in a panel: letters are only letters
    if (state.editingTextId != null || Typing.on) return false
    // Play mode has its own keys
    if (state.presenting) return false
    // A sheet or a dialog is over the canvas: the design waits behind it (Esc closes it, Ctrl+Z still takes back a change made there)
    if (Modals.open) {
        if (e.type == KeyEventType.KeyDown && key == Key.Escape) return Modals.closeTop()
        return EditorUndo.take(e)
    }
    if (key == Key.Spacebar) {
        val down = e.type == KeyEventType.KeyDown
        // On a timeline a short press plays and stops; held, it still moves the canvas
        if (state.motion.on) { if (down && !wasSpace) state.spaceUsed = false; if (!down && !state.spaceUsed) state.motion.playOrStop() }
        state.spaceDown = down
        return true
    }
    if (state.motion.on && motionShortcut(state, e, key)) return true
    if (key == Key.AltLeft || key == Key.AltRight) {
        state.altDown = e.type == KeyEventType.KeyDown
        return true
    }
    if (key == Key.Z && isDesktopPlatform && !e.isCtrlPressed && !e.isMetaPressed && !e.isShiftPressed || key == Key.Z && e.type == KeyEventType.KeyUp) {
        state.zoomKeyDown = e.type == KeyEventType.KeyDown
        return true
    }
    if (e.type != KeyEventType.KeyDown) return false
    // Esc while something is being dragged puts it back
    if (key == Key.Escape && state.interacting && isDesktopPlatform) {
        val was = state.selection
        state.cancelGesture(); state.dragCancelled = true
        state.selection = was.filter { id -> state.nodeMap[id] != null }.toSet()
        return true
    }
    val ctrl = e.isCtrlPressed || e.isMetaPressed
    val shift = e.shiftHeld
    val alt = e.altHeld
    val step = if (shift) 10f else 1f
    if (key == Key.F1) { state.shortcutsOpen = true; return true }
    // The last plugin once more, as in Figma; with Shift, all of them
    if (key == Key.P && ctrl && alt) { if (shift) state.plugins.show() else state.plugins.again(); return true }
    if (key == Key.F4 && !alt) { state.repeatLast(); return true }
    if (key == Key.F2 && state.selection.size == 1) {
        state.renamingId = state.selection.first()
        return true
    }
    // Prototype mode: Delete removes the picked connection, Esc closes the frame strip / unpicks it
    if (state.prototypeMode && !ctrl && !alt) {
        val pn = state.protoNoodle
        if ((key == Key.Delete || key == Key.Backspace) && pn != null && pn.second < state.interactionsOf(pn.first).size) {
            state.removeInteraction(pn.first, pn.second)
            state.protoNoodle = null
            return true
        }
        if (key == Key.Escape && (state.protoPick != null || pn != null || state.protoMenu != null)) {
            state.protoPick = null; state.protoNoodle = null; state.protoMenu = null
            return true
        }
    }
    // Figma's Alt+8 / Alt+9: the Design and Prototype tabs
    if (alt && !ctrl && (key == Key.Eight || key == Key.NumPad8)) { state.setPrototypeMode(false); state.motion.side = false; return true }
    if (alt && !ctrl && (key == Key.Zero || key == Key.NumPad0)) { state.motion.toggle(); return true }
    if (alt && !ctrl && (key == Key.Nine || key == Key.NumPad9)) { state.setPrototypeMode(true); return true }
    // Figma's Alt+Shift: even gaps across and down (H / V), the lines of a text closer or wider (< / >)
    if (alt && shift && !ctrl) {
        val texts = state.selectedNodes.any { it.type == NodeType.TEXT }
        when (key) {
            Key.H -> { state.distribute(true); return true }
            Key.V -> { state.distribute(false); return true }
            Key.Comma, Key.Period -> if (texts) { state.lineHeightBy(if (key == Key.Period) 1f else -1f); return true }
        }
    }
    if (alt && !shift && !ctrl && (key == Key.Comma || key == Key.Period) && state.selectedNodes.any { it.type == NodeType.TEXT }) {
        state.letterSpacingBy(if (key == Key.Period) 0.5f else -0.5f)
        return true
    }
    // Figma's Alt + A/D/H/W/S/V alignment
    if (alt && !ctrl) {
        val op = when (key) {
            Key.A -> AlignOp.LEFT; Key.D -> AlignOp.RIGHT; Key.H -> AlignOp.HCENTER
            Key.W -> AlignOp.TOP; Key.S -> AlignOp.BOTTOM; Key.V -> AlignOp.VCENTER
            else -> null
        }
        if (op != null) { state.align(op); return true }
    }
    if (key == Key.Tab && !ctrl) { state.selectSibling(if (shift) -1 else 1); return true }
    if (ctrl) {
        when (key) {
            Key.R -> if (shift && !alt) state.pasteReplace() else if (alt && state.selectedNodes.any { it.type == NodeType.TEXT }) setTextAlign(state, TextAlignment.RIGHT) else if (state.selection.size == 1) state.renamingId = state.selection.first() else if (state.selection.size > 1) state.renamingMany = true else return false
            Key.S -> state.toast(tr("Saved — Noderaft saves by itself", "Сохранено — Noderaft сохраняет сам"))
            Key.B -> if (state.selectedNodes.any { it.type == NodeType.TEXT }) state.updateSelected("bold") { n -> if (n.type == NodeType.TEXT) n.copy(fontWeight = if (n.fontWeight >= 600) 400 else 700) else n } else return false
            Key.Slash, Key.P -> state.quickActionsOpen = true
            Key.Enter -> if (alt) state.play() else return false
            Key.I -> if (state.selectedNodes.any { it.type == NodeType.TEXT }) state.updateSelected("italic") { n -> if (n.type == NodeType.TEXT) n.copy(italic = !n.italic) else n } else insertImage()
            Key.U -> if (state.selectedNodes.any { it.type == NodeType.TEXT }) state.updateSelected("underline") { n -> if (n.type == NodeType.TEXT) n.copy(textDecoration = n.textDecoration xor 1) else n } else return false
            Key.Period, Key.Comma -> if (shift && state.selectedNodes.any { it.type == NodeType.TEXT }) {
                val dv = if (key == Key.Period) 1f else -1f
                state.updateSelected("fontSize") { n -> if (n.type == NodeType.TEXT) n.sized((n.fontSize + dv * if (alt) 10f else 1f).coerceIn(1f, 999f)) else n }
                state.refitTexts()
            } else return false
            Key.K -> if (alt) state.createComponent() else if (shift) insertImage() else return false
            Key.L -> if (alt && state.selectedNodes.any { it.type == NodeType.TEXT }) setTextAlign(state, TextAlignment.LEFT) else if (shift) state.toggleLocked() else return false
            Key.DirectionLeft -> state.resizeBy(-step, 0f)
            Key.DirectionRight -> state.resizeBy(step, 0f)
            Key.DirectionUp -> state.resizeBy(0f, -step)
            Key.DirectionDown -> state.resizeBy(0f, step)
            Key.Z -> if (alt) return false else if (shift) state.redo() else state.undo()
            // Redo, and when there is nothing to redo — the last action once more
            Key.Y -> if (state.canRedo) state.redo() else state.repeatLast()
            Key.F -> state.findOpen = true
            Key.Delete, Key.Backspace -> if (state.selection.isNotEmpty()) state.deleteSelection() else return false
        Key.Backslash -> state.selectParent()
            Key.C -> if (alt) state.copyStyle() else state.copy()
            Key.X -> if (shift && state.selectedNodes.any { it.type == NodeType.TEXT }) state.toggleStrike() else state.cut()
            Key.V -> if (alt) state.pasteStyle() else if (shift) state.pasteInPlace() else state.paste()
            Key.D -> state.duplicate()
            Key.T -> if (alt && state.selectedNodes.any { it.type == NodeType.TEXT }) setTextAlign(state, TextAlignment.CENTER) else if (alt) state.tidyUp() else return false
            Key.E -> if (shift) state.openDock(Section.EXPORT) else state.flatten()
            Key.O -> if (shift) state.outlineStroke() else return false
            Key.M -> if (alt) state.useAsMask() else return false
            Key.A -> if (shift) state.selectInverse() else state.selectAll()
            Key.G -> when {
                alt -> state.wrapInFrame()
                shift -> state.ungroup()
                else -> state.group()
            }
            Key.H -> if (shift) state.toggleVisible() else state.findOpen = true
            Key.RightBracket -> state.reorder(if (shift) ZOrder.FRONT else ZOrder.FORWARD)
            Key.LeftBracket -> state.reorder(if (shift) ZOrder.BACK else ZOrder.BACKWARD)
            Key.Equals, Key.Plus, Key.NumPadAdd -> state.zoomByAnimated(1.5f)
            Key.Minus, Key.NumPadSubtract -> state.zoomByAnimated(1 / 1.5f)
            Key.Zero -> state.zoomTo100()
            else -> return false
        }
        return true
    }
    when (key) {
        Key.Delete, Key.Backspace -> state.deleteSelection()
        Key.Escape -> when {
            state.shapeBuilder != null -> state.shapeBuilderCancel()
            state.editingPathId != null -> state.finishPen()
            state.contextMenuAt != null -> state.contextMenuAt = null
            state.tool != Tool.SELECT -> state.tool = Tool.SELECT
            else -> state.clearSelection()
        }
        Key.Enter, Key.NumPadEnter -> when {
            shift -> state.selectParent()
            state.selectedNodes.singleOrNull()?.type == NodeType.TEXT -> state.startTextEditing(state.selectedNodes.single().id)
            else -> state.selectChildren()
        }
        Key.DirectionLeft -> state.nudge(-step, 0f)
        Key.DirectionRight -> state.nudge(step, 0f)
        Key.DirectionUp -> state.nudge(0f, -step)
        Key.DirectionDown -> state.nudge(0f, step)
        Key.X -> if (shift) state.swapFillAndStroke() else return false
        Key.V -> if (shift) state.flip(false) else state.tool = Tool.SELECT
        Key.H -> if (shift) state.flip(true) else state.tool = Tool.HAND
        Key.F -> state.tool = Tool.FRAME
        Key.A -> if (shift) state.addAutoLayout() else state.tool = Tool.FRAME
        Key.R -> { state.tool = Tool.RECT; state.lastShapeTool = Tool.RECT }
        Key.O -> { state.tool = Tool.ELLIPSE; state.lastShapeTool = Tool.ELLIPSE }
        Key.L -> { val t = if (shift) Tool.ARROW else Tool.LINE; state.tool = t; state.lastShapeTool = t }
        Key.T -> state.tool = Tool.TEXT
        Key.I -> if (state.selection.isNotEmpty()) {
            state.eyedropper = { c -> state.updateSelected("fill") { n -> n.copy(fills = listOf(app.maket.model.Fill(c))) } }
        } else return false
        Key.N -> state.jumpFrame(if (shift) -1 else 1)
        Key.P -> { val t = if (shift) Tool.PENCIL else Tool.PEN; state.tool = t; state.lastDrawTool = t }
        Key.One -> if (shift) state.zoomToFit() else return setOpacityKey(state, 1)
        Key.Two -> if (shift) state.zoomToSelection() else return setOpacityKey(state, 2)
        Key.Zero -> if (shift) state.zoomTo100() else return setOpacityKey(state, 10)
        // Figma: digits set the selection's opacity (1 = 10 %, 5 = 50 %, 0 = 100 %)
        Key.Three -> return setOpacityKey(state, 3)
        Key.Four -> return setOpacityKey(state, 4)
        Key.Five -> return setOpacityKey(state, 5)
        Key.Six -> return setOpacityKey(state, 6)
        Key.Seven -> return setOpacityKey(state, 7)
        Key.Eight -> return setOpacityKey(state, 8)
        Key.Nine -> return setOpacityKey(state, 9)
        Key.Equals, Key.Plus, Key.NumPadAdd -> state.zoomByAnimated(1.5f)
        Key.Minus, Key.NumPadSubtract -> state.zoomByAnimated(1 / 1.5f)
        else -> return false
    }
    return true
}

private fun setOpacityKey(state: EditorState, tenths: Int): Boolean {
    if (state.selection.isEmpty() || state.editingTextId != null) return false
    state.updateSelected("opacity") { it.copy(opacity = tenths / 10f) }
    state.toast(tr("Opacity ${tenths * 10}%", "Непрозрачность ${tenths * 10}%"))
    return true
}

/** Dropdown on desktop; a bottom sheet you can swipe down on phones. */
@Composable
private fun AdaptiveMenu(expanded: Boolean, compact: Boolean, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (compact) {
        if (!expanded) return
        app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp), content = content)
        }
    } else {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.large, content = content)
    }
}

/** Phone action menu: a swipe-to-dismiss sheet with the grouped actions. */
@Composable
fun ActionSheet(state: EditorState, onDismiss: () -> Unit, onInsertImage: () -> Unit) {
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        val sel = state.selectedNodes
        Text(
            if (sel.size == 1) sel[0].name else if (sel.isEmpty()) tr("Canvas", "Холст") else tr("${sel.size} layers", "Слоёв: ${sel.size}"),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        val scroll = rememberScrollState()
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp).sheetWindow(scroll).verticalScroll(scroll)) {
            ActionMenu(state, compact = true, onDismiss = onDismiss, onInsertImage = onInsertImage)
        }
    }
}

/** A small pill snackbar: inverse surface, one line, optional tonal "Undo" button with an icon. */
@Composable
private fun CompactSnackbar(data: androidx.compose.material3.SnackbarData) {
    val colors = MaterialTheme.colorScheme
    val action = data.visuals.actionLabel
    // Material 3: the inverse-surface snackbar. Expressive: in the theme's own colour (primary container)
    val e = app.maket.ui.theme.isExpressive
    Surface(
        shape = app.maket.ui.theme.rounded(24.dp, 4.dp),
        color = if (e) colors.primaryContainer else colors.inverseSurface,
        contentColor = if (e) colors.onPrimaryContainer else colors.inverseOnSurface,
        shadowElevation = 3.dp,
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
    ) {
        Row(
            Modifier.heightIn(min = 44.dp).padding(start = 18.dp, end = if (action != null) 6.dp else 18.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (action != null) {
                Spacer(Modifier.width(12.dp))
                Row(
                    // Material 3 snackbar action: a text button in inverse primary; Expressive gives it a soft pill
                    Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(if (e) colors.primary else Color.Transparent)
                        .clickable { data.performAction() }.padding(start = 10.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, null, Modifier.size(18.dp), tint = if (e) colors.onPrimary else colors.inversePrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(action, style = MaterialTheme.typography.labelLarge, color = if (e) colors.onPrimary else colors.inversePrimary)
                }
            }
        }
    }
}


/**
 * One floating group for the canvas: layers, component library and zoom —
 * instead of three separate buttons stacked in the corner.
 */
@Composable
private fun CanvasControls(state: EditorState, onLayers: () -> Unit, layersOn: Boolean, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    var zoomMenu by remember { mutableStateOf(false) }
    if (!app.maket.ui.theme.isExpressive && compact) {
        // Material 3 on a phone: nothing floats over the canvas. Layers open from the title (or an edge swipe),
        // the library from "+", and zoom lives in the ⋮ menu; the zoom level shows briefly while it changes
        ZoomBadge(state)
        return
    }
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: two small FABs (layers, library — tonal while open) and the zoom as a small FAB-shaped
        // label, 8 dp apart, floating over the canvas above the bottom app bar
        val zoomSlide = app.maket.ui.components.rememberDragMenuState()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tip(tr("Layers & pages", "Слои и страницы")) {
                androidx.compose.material3.SmallFloatingActionButton(
                    onClick = { Haptics.play(Haptic.TICK); onLayers() },
                    containerColor = if (layersOn) colors.secondaryContainer else app.maket.ui.theme.chromeColor(),
                    contentColor = if (layersOn) colors.onSecondaryContainer else colors.onSurfaceVariant,
                ) { Icon(MaketIcons.Layers, tr("Layers & pages", "Слои и страницы")) }
            }
            Tip(tr("Components", "Компоненты")) {
                androidx.compose.material3.SmallFloatingActionButton(
                    onClick = { Haptics.play(Haptic.TICK); state.libraryOpen = !state.libraryOpen; if (state.libraryOpen) state.dockOpen = false },
                    containerColor = if (state.libraryOpen) colors.secondaryContainer else app.maket.ui.theme.chromeColor(),
                    contentColor = if (state.libraryOpen) colors.onSecondaryContainer else colors.onSurfaceVariant,
                ) { Icon(MaketIcons.Components, tr("Components", "Компоненты")) }
            }
            Box {
                Surface(
                    onClick = { Haptics.play(Haptic.TICK); zoomMenu = true },
                    shape = MaterialTheme.shapes.medium,
                    color = if (zoomMenu) colors.secondaryContainer else app.maket.ui.theme.chromeColor(),
                    shadowElevation = 3.dp,
                    modifier = Modifier.height(40.dp).widthIn(min = 64.dp).slideToMenu(zoomSlide, open = { zoomMenu = true }, close = { zoomMenu = false }),
                ) {
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        app.maket.ui.components.AnimatedCount("${(state.scale * 100).roundToInt()}%", MaterialTheme.typography.labelLarge, colors.onSurface)
                    }
                }
                DropdownMenu(expanded = zoomMenu, onDismissRequest = { zoomMenu = false }) {
                    app.maket.ui.components.DragMenuScope(zoomSlide) { Column {
                        MenuRow(Icons.Outlined.Add, tr("Zoom in", "Увеличить"), onClick = { state.zoomByAnimated(1.5f) })
                        MenuRow(Icons.Outlined.Remove, tr("Zoom out", "Уменьшить"), onClick = { state.zoomByAnimated(1 / 1.5f) })
                        MenuRow(MaketIcons.Size, tr("Zoom to fit", "Показать всё"), onClick = { zoomMenu = false; state.zoomToFit() })
                        MenuRow(Icons.Outlined.CenterFocusStrong, tr("Zoom to selection", "К выделенному"), onClick = { zoomMenu = false; state.zoomToSelection() })
                        MenuRow(Icons.Outlined.FitScreen, "100%", onClick = { zoomMenu = false; state.zoomTo100() })
                    } }
                }
            }
        }
        return
    }
    // Same floating-toolbar surface as the top and bottom bars (surface container, level 3)
    Surface(shape = CircleShape, color = colors.surfaceContainer, shadowElevation = 6.dp, modifier = Modifier.height(56.dp)) {
        // 6 dp inset on every side: the connected group's round ends are concentric with the pill
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            app.maket.ui.components.ConnectedIcons(listOf(
                app.maket.ui.components.ConnectedIcon(MaketIcons.Layers, tr("Layers & pages", "Слои и страницы"), selected = layersOn, onClick = { onLayers() }),
                app.maket.ui.components.ConnectedIcon(MaketIcons.Components, tr("Components", "Компоненты"), selected = state.libraryOpen, onClick = {
                    state.libraryOpen = !state.libraryOpen
                    if (state.libraryOpen) state.dockOpen = false
                }),
            ), height = 44.dp, fill = false, itemWidth = 50.dp)
            val zoomSlide = app.maket.ui.components.rememberDragMenuState()
            Box {
                Box(
                    Modifier.padding(start = 2.dp).height(44.dp).widthIn(min = 64.dp).slideToMenu(zoomSlide, open = { zoomMenu = true }, close = { zoomMenu = false }).clip(CircleShape)
                        .background(if (zoomMenu) colors.secondaryContainer else Color.Transparent)
                        .clickable { Haptics.play(Haptic.TICK); zoomMenu = true }.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    app.maket.ui.components.AnimatedCount("${(state.scale * 100).roundToInt()}%", MaterialTheme.typography.labelLarge, colors.onSurface)
                }
                DropdownMenu(expanded = zoomMenu, onDismissRequest = { zoomMenu = false }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh) {
                  app.maket.ui.components.DragMenuScope(zoomSlide) { Column {
                    app.maket.ui.components.ConnectedIcons(listOf(
                        app.maket.ui.components.ConnectedIcon(Icons.Outlined.Remove, tr("Zoom out", "Уменьшить"), onClick = { state.zoomByAnimated(1 / 1.5f) }),
                        app.maket.ui.components.ConnectedIcon(Icons.Outlined.Add, tr("Zoom in", "Увеличить"), onClick = { state.zoomByAnimated(1.5f) }),
                    ), Modifier.width(220.dp).padding(horizontal = 8.dp, vertical = 4.dp), height = 44.dp)
                    MenuRow(MaketIcons.Size, tr("Zoom to fit", "Показать всё"), onClick = { zoomMenu = false; state.zoomToFit() })
                    MenuRow(Icons.Outlined.CenterFocusStrong, tr("Zoom to selection", "К выделенному"), onClick = { zoomMenu = false; state.zoomToSelection() })
                    MenuRow(Icons.Outlined.FitScreen, "100%", onClick = { zoomMenu = false; state.zoomTo100() })
                  } }
                }
            }
        }
    }
}

/**
 * The zoom level, shown for a moment while it changes (a pinch, a zoom command) and then gone — an M3 plain
 * tooltip-style label (inverse surface, small corners) that fades in and out on the standard effects curve.
 */
@Composable
private fun ZoomBadge(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    val pct = (state.scale * 100).roundToInt()
    var shown by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf(true) }
    val born = remember { kotlin.time.TimeSource.Monotonic.markNow() }
    LaunchedEffect(pct) {
        // Not for the fit that happens as the file opens — only for zooming the user does
        if (first || born.elapsedNow().inWholeMilliseconds < 1500) { first = false; return@LaunchedEffect }
        shown = true
        kotlinx.coroutines.delay(1200)
        shown = false
    }
    androidx.compose.animation.AnimatedVisibility(shown, enter = fadeIn(Motion.effects()), exit = fadeOut(Motion.effects())) {
        Surface(shape = MaterialTheme.shapes.extraSmall, color = colors.inverseSurface, contentColor = colors.inverseOnSurface) {
            app.maket.ui.components.AnimatedCount("$pct%", MaterialTheme.typography.labelLarge, colors.inverseOnSurface, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun ControlToggle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val bg by androidx.compose.animation.animateColorAsState(if (on) colors.primaryContainer else Color.Transparent, Motion.effects(), label = "ctl")
    Box(
        Modifier.size(44.dp).pressScale(interaction, 0.88f).clip(CircleShape).background(bg)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(22.dp), tint = if (on) colors.onPrimaryContainer else colors.onSurface) }
}


/**
 * After an export or an import: what happened and where, with a way to open an exported file.
 * Drawn over every panel — at the top while a sheet is open (so the sheet never hides it), at the bottom otherwise.
 */
@Composable
internal fun NoticeCard(state: EditorState) {
    val done = state.notice
    var last by remember { mutableStateOf(done) }
    if (done != null) last = done
    LaunchedEffect(done) { if (done != null) { kotlinx.coroutines.delay(5000); if (state.notice === done) state.notice = null } }
    val host = app.maket.ui.components.LocalSheetHost.current
    app.maket.ui.components.HostOverlay {
        val top = state.dockOpen || state.stylesOpen || (host?.entries?.isNotEmpty() == true)
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            AnimatedVisibility(
                done != null,
                Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).padding(top = 72.dp, bottom = 96.dp),
                enter = fadeIn(Motion.effects()) + androidx.compose.animation.slideInVertically(Motion.intOffsetSmooth) { if (top) -it / 2 else it / 2 } + androidx.compose.animation.scaleIn(Motion.smooth(), initialScale = 0.92f),
                exit = fadeOut(Motion.effects()) + androidx.compose.animation.slideOutVertically(Motion.intOffsetSmooth) { if (top) -it / 2 else it / 2 },
            ) {
                val n = last ?: return@AnimatedVisibility
                val colors = MaterialTheme.colorScheme
                androidx.compose.material3.Surface(
                    shape = app.maket.ui.theme.rounded(24.dp, 4.dp), color = colors.inverseSurface, contentColor = colors.inverseOnSurface, shadowElevation = 6.dp,
                    modifier = Modifier.widthIn(max = 480.dp),
                    onClick = { state.notice = null },
                ) {
                    Row(Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(colors.inversePrimary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
                        }
                        Column(Modifier.weight(1f, fill = false).padding(horizontal = 12.dp)) {
                            Text(n.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (n.detail.isNotEmpty()) Text(n.detail, style = MaterialTheme.typography.bodySmall, color = colors.inverseOnSurface.copy(alpha = 0.75f), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        if (n.openable) TextButton(
                            onClick = { state.notice = null; if (!app.maket.platform.openLastExport()) state.toast(tr("Couldn’t open", "Не удалось открыть")) },
                            colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = colors.inversePrimary),
                        ) { Text(tr("Open", "Открыть")) }
                        else Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}


/** Version history: earlier copies of this file (saved every 10 minutes of work), one tap to bring one back. */
@Composable
private fun VersionsSheet(state: EditorState, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var stamps by remember { mutableStateOf<List<Long>?>(null) }
    LaunchedEffect(Unit) { stamps = app.maket.data.Repository.listVersions(state.document.id) }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        val colors = MaterialTheme.colorScheme // (those of the sheet)
        app.maket.ui.components.SheetTitle(tr("Version history", "История версий"), line = tr("A copy is kept every 10 minutes of work. Restoring can be undone.", "Копия сохраняется каждые 10 минут работы. Восстановление можно отменить."))
        val list = stamps
        if (list != null && list.isEmpty()) {
            Text(tr("No earlier versions yet", "Ранних версий пока нет"), color = colors.onSurfaceVariant, modifier = Modifier.padding(24.dp))
        }
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f, fill = false).sheetWindow(scroll).verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            list.orEmpty().forEachIndexed { i, t ->
                val last = list!!.lastIndex
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) 20.dp else 6.dp, topEnd = if (i == 0) 20.dp else 6.dp,
                    bottomStart = if (i == last) 20.dp else 6.dp, bottomEnd = if (i == last) 20.dp else 6.dp,
                )
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(colors.surfaceBright).clickable {
                        scope.launch {
                            app.maket.data.Repository.loadVersion(state.document.id, t)?.let { state.restoreVersion(it) }
                            onDismiss()
                        }
                    }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.History, null, tint = colors.primary)
                    val d = (app.maket.platform.nowMillis() - t) / 60_000L
                    Text(
                        when {
                            d < 1 -> tr("Just now", "Только что")
                            d < 60 -> tr("$d min ago", "$d мин назад")
                            d < 60 * 24 -> tr("${d / 60} h ago", "${d / 60} ч назад")
                            else -> tr("${d / 1440} days ago", "${d / 1440} дн назад")
                        },
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 16.dp),
                    )
                    Text(tr("Restore", "Вернуть"), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                }
            }
        }
    }
}


/**
 * The line between a side panel and the canvas. It looks like the usual divider, but its edge can be
 * dragged to make the panel wider or narrower (double click: back to the default width).
 */
@Composable
private fun PanelSplitter(onDrag: (Float) -> Unit, onDone: () -> Unit, onReset: () -> Unit) {
    val density = LocalDensity.current
    var hot by remember { mutableStateOf(false) }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val colors = MaterialTheme.colorScheme
    val lineColor by androidx.compose.animation.animateColorAsState(
        if (hot || hovered) colors.primary else colors.outlineVariant, label = "splitter",
    )
    Box(Modifier.fillMaxHeight().width(1.dp).zIndex(2f)) {
        Box(Modifier.fillMaxHeight().width(if (hot || hovered) 2.dp else 1.dp).align(Alignment.Center).background(lineColor))
        Box(
            Modifier.fillMaxHeight().requiredWidth(10.dp).align(Alignment.Center)
                .hoverable(interaction)
                .pointerHoverIcon(app.maket.platform.resizeHorizontalPointer)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onReset() })
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { hot = true },
                        onDragEnd = { hot = false; onDone() },
                        onDragCancel = { hot = false; onDone() },
                    ) { ch, dx ->
                        ch.consume()
                        onDrag(with(density) { dx.toDp().value })
                    }
                },
        )
    }
}
