// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ContentPasteGo
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.ui.components.sheetWindow
import app.maket.plugins.Plugin
import app.maket.plugins.PluginApart
import app.maket.plugins.PluginAround
import app.maket.plugins.PluginDesk
import app.maket.plugins.PluginHint
import app.maket.plugins.PluginPage
import app.maket.plugins.PluginReader
import app.maket.plugins.PluginRun
import app.maket.plugins.PluginSamples
import app.maket.plugins.PluginStore
import app.maket.plugins.PluginWindow
import app.maket.plugins.pickPluginFolder
import app.maket.plugins.pluginFolders
import app.maket.plugins.pluginWindowsApart
import app.maket.plugins.readPluginFolder
import app.maket.plugins.renamed
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.AnimatedDialog
import app.maket.ui.components.Busy
import app.maket.ui.components.ConfirmDialog
import app.maket.ui.components.ConnectedToggle
import app.maket.ui.components.DialogCard
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import app.maket.ui.components.FloatingSheet
import app.maket.ui.components.LazyColumn
import app.maket.ui.components.RenameDialog
import app.maket.ui.components.SegmentedGroup
import app.maket.ui.components.SegmentedItem
import app.maket.ui.components.SheetTabs
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.TonalChip
import app.maket.ui.components.takesFocus
import app.maket.ui.components.verticalScroll
import app.maket.ui.theme.rounded
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt

private fun iconOf(sample: String): ImageVector = when (sample) {
    "data" -> Icons.Outlined.DataObject; "contrast" -> Icons.Outlined.Contrast; "shades" -> Icons.Outlined.Palette; "grid" -> Icons.Outlined.GridView; "waves" -> Icons.Outlined.WaterDrop; "tokens" -> Icons.Outlined.Code
    else -> Icons.Outlined.Extension
}

/** The app's colours under the names Figma's own pages for plugins know them by. */
internal fun figmaColors(c: ColorScheme): Pair<Map<String, String>, Boolean> {
    fun hex(x: androidx.compose.ui.graphics.Color) = "#" + (x.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')
    val m = LinkedHashMap<String, String>()
    fun put(n: String, x: androidx.compose.ui.graphics.Color) { m["--figma-color-$n"] = hex(x) }
    put("bg", c.surface); put("bg-secondary", c.surfaceContainer); put("bg-tertiary", c.surfaceContainerHigh); put("bg-hover", c.surfaceContainerHigh); put("bg-pressed", c.surfaceContainerHighest); put("bg-disabled", c.surfaceContainerHighest); put("bg-inverse", c.inverseSurface)
    put("bg-brand", c.primary); put("bg-brand-hover", c.primary); put("bg-brand-pressed", c.primary); put("bg-brand-secondary", c.primaryContainer); put("bg-brand-tertiary", c.primaryContainer)
    put("bg-selected", c.secondaryContainer); put("bg-selected-hover", c.secondaryContainer); put("bg-selected-secondary", c.surfaceContainerHigh); put("bg-selected-strong", c.primary); put("bg-selected-tertiary", c.surfaceContainer)
    put("bg-component", c.tertiary); put("bg-component-tertiary", c.tertiaryContainer); put("bg-danger", c.error); put("bg-danger-hover", c.error); put("bg-danger-tertiary", c.errorContainer); put("bg-warning", c.tertiaryContainer); put("bg-success", c.primaryContainer)
    put("border", c.outlineVariant); put("border-strong", c.outline); put("border-disabled", c.outlineVariant); put("border-brand", c.primary); put("border-brand-strong", c.primary); put("border-selected", c.primary); put("border-selected-strong", c.primary); put("border-danger", c.error); put("border-danger-strong", c.error)
    for (k in listOf("text", "icon")) {
        put(k, c.onSurface); put("$k-secondary", c.onSurfaceVariant); put("$k-tertiary", c.outline); put("$k-disabled", c.outline); put("$k-hover", c.onSurface); put("$k-brand", c.primary); put("$k-brand-secondary", c.onPrimaryContainer); put("$k-selected", c.primary); put("$k-component", c.tertiary)
        put("$k-danger", c.error); put("$k-warning", c.onTertiaryContainer); put("$k-success", c.primary); put("$k-onbrand", c.onPrimary); put("$k-ondanger", c.onError); put("$k-onselected", c.onSecondaryContainer); put("$k-oncomponent", c.onTertiary); put("$k-oninverse", c.inverseOnSurface)
        put("$k-onsuccess", c.onPrimaryContainer); put("$k-onwarning", c.onTertiaryContainer); put("$k-ondisabled", c.outline)
    }
    return m to (c.surface.luminance() < 0.4f)
}

/** What plugins need of the screen, and everything of theirs that is over the canvas. */
@Composable
internal fun BoxScope.PluginLayer(state: EditorState) {
    val desk = state.plugins
    val scope = rememberCoroutineScope()
    val colors = rememberUpdatedState(MaterialTheme.colorScheme)
    val clip = LocalClipboardManager.current
    val links = LocalUriHandler.current
    val around = remember(state) {
        PluginAround(
            onScreen = { f -> runBlocking(Dispatchers.Main) { f() } },
            colors = { figmaColors(colors.value) },
            openLink = { u -> scope.launch { runCatching { links.openUri(u) } } },
            copy = { clip.setText(AnnotatedString(it)) },
            keepVersion = { app.maket.data.Repository.keepVersion(it) },
        )
    }
    SideEffect { desk.around = around; desk.scope = scope; app.maket.mcp.Mcp.state = state }
    DisposableEffect(state) { onDispose { if (app.maket.mcp.Mcp.state === state) app.maket.mcp.Mcp.state = null; desk.stop(); desk.around = null; desk.scope = null } }
    // A plugin that listens hears of what is done here (many changes in a row are one)
    val live = desk.run?.takeIf { !it.over }
    LaunchedEffect(live) {
        if (live == null) return@LaunchedEffect
        snapshotFlow { Triple(state.document, state.selection, state.pageId) }.collectLatest { delay(if (state.interacting) 120 else 30); live.nudge() }
    }
    desk.run?.let { r -> r.window?.let { w -> androidx.compose.runtime.key(w) { if (pluginWindowsApart) ApartWindow(desk, r, w) else FloatingPlugin(state, desk, r, w) } } }

    if (desk.open) PluginsSheet(state, desk)
    desk.found?.let { FoundDialog(desk, it) }
    desk.asks?.let { c -> desk.run?.let { r -> AskDialog(desk, r, c.name, c.parameters) } }
    if (desk.console) desk.run?.let { ConsoleSheet(state, desk, it) }
    var last by remember { mutableStateOf<String?>(null) }
    desk.editing?.let { last = it }
    FullScreenPage(desk.editing != null, onBack = { desk.edit(null) }) { last?.let { id -> androidx.compose.runtime.key(id) { PluginEditor(state, desk, id) } } }
}

// ---------------------------------------------------------------- at work

/** The words on top of a plugin's window: its name, whether it is busy, what can be done with it. */
@Composable
private fun WindowHead(desk: PluginDesk, r: PluginRun, w: PluginWindow, modifier: Modifier, folded: Boolean?, onFold: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var long by remember { mutableStateOf(false) }
    LaunchedEffect(r.busySince) { long = false; if (r.busySince != 0L) { delay(400); long = true } }
    Row(modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (long) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(iconOf(r.plugin.sample), null, Modifier.size(20.dp), tint = c.primary)
        }
        Text(w.title, style = MaterialTheme.typography.titleSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp, end = 4.dp))
        if (r.failed != null) IconButton(onClick = { desk.console = true }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Terminal, tr("Console", "Консоль"), Modifier.size(20.dp), tint = c.error) }
        if (r.plugin.made && r.plugin.sample.isEmpty()) IconButton(onClick = { desk.edit(r.plugin.id) }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Code, tr("Code", "Код"), Modifier.size(20.dp), tint = c.onSurfaceVariant) }
        if (folded != null) IconButton(onClick = onFold, Modifier.size(40.dp)) { Icon(if (folded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (folded) tr("Show", "Развернуть") else tr("Fold", "Свернуть"), Modifier.size(22.dp), tint = c.onSurfaceVariant) }
        IconButton(onClick = { r.close() }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Close, tr("Close", "Закрыть"), Modifier.size(20.dp), tint = c.onSurfaceVariant) }
    }
}

@Composable
private fun ApartWindow(desk: PluginDesk, r: PluginRun, w: PluginWindow) = PluginApart(w, desk.canvas, onClose = { r.close() }) { drag -> WindowHead(desk, r, w, drag, null) {} }

/** On a phone the window is a card over the canvas: it can be moved by its head and folded, so that the design is seen. */
@Composable
private fun BoxScope.FloatingPlugin(state: EditorState, desk: PluginDesk, r: PluginRun, w: PluginWindow) {
    val density = LocalDensity.current
    val c = MaterialTheme.colorScheme
    var whole by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    BoxWithConstraints(Modifier.matchParentSize().onGloballyPositioned { whole = it.boundsInWindow() }) {
        val top = WindowInsets.statusBars.getTop(density); val ime = WindowInsets.ime.getBottom(density); val nav = WindowInsets.navigationBars.getBottom(density)
        val full = constraints.maxWidth to constraints.maxHeight
        val gap = with(density) { 8.dp.toPx() }
        val low = maxOf(ime, nav).toFloat()
        val room = with(density) { (full.second - top - low - gap * 2).toDp() }
        val wide = minOf(w.width.dp, maxWidth - 16.dp)
        var folded by remember { mutableStateOf(false) }
        // (a window made for a wider place is shown smaller, so it needs less height, too)
        val k = (wide / w.width.dp).coerceAtMost(1f)
        val tall = minOf(w.height.dp * k, if (ime > 0) room - 48.dp else (room - 48.dp) * 0.78f).coerceAtLeast(60.dp)
        val bodyH by androidx.compose.animation.core.animateDpAsState(if (folded) 0.dp else tall, Motion.smooth(), label = "plugin")
        val size = with(density) { wide.toPx() to (tall + 48.dp).toPx() }
        // Where its upper left corner is; it begins above the toolbar, in the middle
        var at by remember { mutableStateOf<Offset?>(null) }
        val home = Offset((full.first - size.first) / 2f, full.second - low - with(density) { 104.dp.toPx() } - size.second)
        LaunchedEffect(w.at) { w.at?.let { (x, y) -> at = with(density) { Offset(x.dp.toPx(), y.dp.toPx()) } } }
        // It may be pushed far over the sides and down past the lower edge: a piece of its head stays, to pull it back by. (Over a keyboard it stands whole: one types into it)
        fun kept(o: Offset): Offset {
            val h = with(density) { bodyH.toPx() + 48.dp.toPx() }; val hold = with(density) { 88.dp.toPx() }; val head = with(density) { 48.dp.toPx() }
            val y1 = if (ime > 0) full.second - low - gap - h else full.second - low - head
            return Offset(o.x.coerceIn(minOf(gap, hold - size.first), maxOf(gap, full.first - hold)), o.y.coerceIn(top + gap, maxOf(top + gap, y1)))
        }
        val shown by animateFloatAsState(if (w.shown) 1f else 0f, Motion.effects(), label = "shown")
        var come by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { come = true }
        val grow by animateFloatAsState(if (come) 1f else 0.9f, Motion.spatial(), label = "come")
        Surface(
            shape = rounded(24.dp, 20.dp), color = c.surfaceContainerHigh, shadowElevation = 8.dp,
            modifier = Modifier.offset { if (w.shown || shown > 0f) kept(at ?: home).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } else IntOffset(full.first * 3, 0) }
                .width(wide).graphicsLayer { alpha = shown * ((grow - 0.9f) * 10f).coerceIn(0f, 1f); scaleX = grow; scaleY = grow },
        ) {
            Column {
                val here = rememberUpdatedState(kept(at ?: home))
                SideEffect { w.onCanvas = { x, y -> with(density) { here.value + Offset((x * k).dp.toPx(), (y * k).dp.toPx() + 48.dp.toPx()) - (desk.canvas.topLeft - whole.topLeft) } } }
                SideEffect { w.covers = { androidx.compose.ui.geometry.Rect(here.value - (desk.canvas.topLeft - whole.topLeft), with(density) { androidx.compose.ui.geometry.Size(wide.toPx(), bodyH.toPx() + 48.dp.toPx()) }) } }
                WindowHead(desk, r, w, Modifier.pointerInput(w) { detectDragGestures(onDragStart = { at = here.value }) { ch, d -> ch.consume(); at = kept((at ?: here.value) + d) } }, folded) { folded = !folded }
                Box(Modifier.fillMaxWidth().height(bodyH).clipToBounds().background(c.surface), contentAlignment = Alignment.TopStart) { PluginPage(w, Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).height(tall)) }
            }
        }
    }
}

/** Under the top bar, while a plugin is at it without a window: what goes on and how to stop it. */
@Composable
internal fun PluginRunning(state: EditorState) {
    val desk = state.plugins; val r = desk.run
    var long by remember { mutableStateOf(false) }
    val on = r != null && !r.over && desk.asks == null && r.window == null && (r.busySince != 0L || r.listening)
    LaunchedEffect(r, on) { long = false; if (on) { delay(600); long = true } }
    AnimatedVisibility(on && long, enter = fadeIn(Motion.effects()) + scaleIn(Motion.spatial(), initialScale = 0.9f), exit = fadeOut(Motion.effects()) + scaleOut(Motion.effects(), targetScale = 0.95f)) {
        val c = MaterialTheme.colorScheme
        val name = app.maket.ui.components.lingering(r?.plugin?.name).orEmpty()
        Surface(shape = CircleShape, color = c.secondaryContainer, contentColor = c.onSecondaryContainer, shadowElevation = 3.dp, modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp)) {
            Row(Modifier.height(48.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (r?.busySince != 0L) Busy(size = 20.dp) else Icon(Icons.Outlined.Extension, null, Modifier.size(20.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).padding(horizontal = 12.dp))
                Row(Modifier.height(36.dp).clip(CircleShape).background(c.secondary).clickable { Haptics.play(Haptic.CLICK); desk.stop() }.padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Stop, null, Modifier.size(18.dp), tint = c.onSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Stop", "Стоп"), style = MaterialTheme.typography.labelLarge, color = c.onSecondary, maxLines = 1)
                }
            }
        }
    }
}

/** Where the app's own short messages come up: what the plugin says, and what went wrong in it. */
@Composable
internal fun PluginNotes(state: EditorState, modifier: Modifier = Modifier) {
    val desk = state.plugins; val r = desk.run
    val c = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val note = r?.note
    LaunchedEffect(note) { if (r != null && note != null && note.millis > 0) { delay(note.millis); r.noteGone(note, true) } }
    var read by remember { mutableStateOf<PluginRun?>(null) }
    val bad = r?.takeIf { it.failed != null && it !== read && !desk.console && desk.editing == null }
    LaunchedEffect(desk.console, desk.editing) { if (desk.console || desk.editing != null) read = r }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedVisibility(bad != null, enter = fadeIn(Motion.effects()) + scaleIn(Motion.spatial(), initialScale = 0.92f) + expandVertically(Motion.intSizeSmooth, clip = false), exit = fadeOut(Motion.effects()) + shrinkVertically(Motion.intSizeSmooth, clip = false)) {
            val it = app.maket.ui.components.lingering(bad)
            Surface(shape = rounded(24.dp, 12.dp), color = c.errorContainer, contentColor = c.onErrorContainer, shadowElevation = 3.dp, modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp)) {
                Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)) {
                    Text(tr("“${it?.plugin?.name}” has stopped", "«${it?.plugin?.name}»: ошибка"), style = MaterialTheme.typography.titleSmall)
                    Text(it?.failed.orEmpty(), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        val ink = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = c.onErrorContainer)
                        TextButton(onClick = { read = it }, colors = ink) { Text(tr("Close", "Закрыть")) }
                        TextButton(onClick = { desk.console = true }, colors = ink) { Text(tr("Details", "Подробнее")) }
                    }
                }
            }
        }
        AnimatedVisibility(note != null, enter = fadeIn(Motion.effects()) + scaleIn(Motion.spatial(), initialScale = 0.92f) + expandVertically(Motion.intSizeSmooth, clip = false), exit = fadeOut(Motion.effects()) + shrinkVertically(Motion.intSizeSmooth, clip = false)) {
            val n = app.maket.ui.components.lingering(note)
            val back = if (n?.error == true) c.errorContainer else if (e) c.primaryContainer else c.inverseSurface
            val ink = if (n?.error == true) c.onErrorContainer else if (e) c.onPrimaryContainer else c.inverseOnSurface
            Surface(shape = rounded(24.dp, 4.dp), color = back, contentColor = ink, shadowElevation = 3.dp, modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp)) {
                Row(Modifier.clickable { if (n != null) r?.noteGone(n, false) }.heightIn(min = 44.dp).padding(start = 18.dp, end = if (n?.button != null) 6.dp else 18.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n?.text.orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                    n?.button?.let { b ->
                        Box(Modifier.padding(start = 12.dp).height(32.dp).clip(CircleShape).background(ink.copy(alpha = 0.14f)).clickable { Haptics.play(Haptic.CLICK); r?.noteButton(n); if (n.console) desk.console = true }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Text(b, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** What the plugin asks for before it does its work, with its own suggestions as one types. */
@Composable
private fun AskDialog(desk: PluginDesk, r: PluginRun, title: String, l: List<app.maket.plugins.PluginParameter>) {
    val words = remember(r) { mutableStateMapOf<String, String>() }
    val given = remember(r) { mutableStateMapOf<String, JsonElement>() }
    var at by remember(r) { mutableIntStateOf(0) }
    val p = l.getOrNull(at) ?: return
    val c = MaterialTheme.colorScheme
    val word = words[p.key].orEmpty()
    LaunchedEffect(at, word) { r.suggest(p.key, word, given.filterKeys { it != p.key }) }
    LaunchedEffect(r.over) { if (r.over) desk.stop() }
    fun ready(q: app.maket.plugins.PluginParameter) = q.optional || q.key in given || q.free && words[q.key].orEmpty().isNotBlank()
    fun take(h: PluginHint?) {
        if (h != null) { given[p.key] = PluginRun.hintValue(h); words[p.key] = h.name } else if (word.isBlank()) given.remove(p.key) else if (p.key !in given) given[p.key] = JsonPrimitive(word)
        Haptics.play(Haptic.TICK)
        if (at < l.size - 1) at++ else if (l.all(::ready)) desk.answered(given.toMap())
    }
    // (a plugin that suggests filters what it has itself; when it doesn't, the words typed do)
    val hints = r.hints.let { h -> if (word.isBlank() || p.key in given) h else h.filter { it.name.contains(word, true) }.ifEmpty { h } }.take(60)
    AnimatedDialog(onDismissRequest = { desk.stop() }) {
        DialogCard(title, icon = Icons.Outlined.Extension, buttons = {
            TextButton(onClick = { if (at > 0) at-- else desk.stop() }) { Text(if (at > 0) tr("Back", "Назад") else tr("Cancel", "Отмена")) }
            val end = at == l.size - 1
            Button(onClick = { take(null) }, enabled = ready(p)) { Text(if (end) tr("Run", "Запустить") else tr("Next", "Дальше")) }
        }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (l.size > 1) Text(tr("${at + 1} of ${l.size}", "${at + 1} из ${l.size}"), style = MaterialTheme.typography.labelMedium, color = c.primary)
                androidx.compose.runtime.key(at) {
                    OutlinedTextField(
                        // (read right here: what is taken outside comes a frame later, and the cursor would jump)
                        value = words[p.key].orEmpty(), onValueChange = { words[p.key] = it; given.remove(p.key) }, singleLine = true, shape = rounded(16.dp, 4.dp),
                        label = { Text(p.name + if (p.optional) tr(" (optional)", " (можно пропустить)") else "") }, supportingText = p.about.takeIf { it.isNotBlank() }?.let { t -> { Text(t) } },
                        keyboardOptions = KeyboardOptions(imeAction = if (at == l.size - 1) ImeAction.Go else ImeAction.Next), keyboardActions = KeyboardActions { if (!p.free && p.key !in given && hints.isNotEmpty()) take(hints.first()) else if (ready(p)) take(null) },
                        modifier = Modifier.fillMaxWidth().takesFocus(),
                    )
                }
                r.hintNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                if (hints.isNotEmpty()) Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(rounded(16.dp)).background(c.surfaceContainerHighest).verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                    hints.forEach { h -> Text(h.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clickable { take(h) }.padding(horizontal = 16.dp, vertical = 10.dp)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the list

@Composable
private fun Way(icon: ImageVector, title: String, about: String, onClick: () -> Unit, below: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(rounded(20.dp)).background(c.surfaceBright)) {
        Row(Modifier.fillMaxWidth().clickable { Haptics.play(Haptic.CLICK); onClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = c.primary)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(about, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
        below?.invoke()
    }
}

@Composable
private fun PluginsSheet(state: EditorState, desk: PluginDesk) {
    LaunchedEffect(Unit) { PluginStore.ensure(); kotlinx.coroutines.withContext(Dispatchers.Default) { delay(400); app.maket.plugins.warmPluginPages() } }
    val c = MaterialTheme.colorScheme
    FloatingSheet(onDismissRequest = { desk.open = false }, halfFraction = 0.72f) {
        val c = MaterialTheme.colorScheme // (those of the sheet)
        val sheet = this
        app.maket.ui.components.SheetTitle(tr("Plugins", "Плагины"))
        SheetTabs(listOf(tr("Plugins", "Плагины"), tr("Add", "Добавить"), tr("Make", "Создать")), desk.page, { desk.page = it; desk.trouble = null })
        Spacer(Modifier.height(12.dp))
        with(sheet) {
            Column(Modifier.weight(1f, fill = false)) {
                AnimatedVisibility(desk.busy != null, enter = expandVertically(Motion.intSizeSmooth) + fadeIn(Motion.effects()), exit = shrinkVertically(Motion.intSizeSmooth) + fadeOut(Motion.effects())) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp).clip(rounded(20.dp)).background(c.secondaryContainer).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Busy(size = 20.dp)
                        Text(app.maket.ui.components.lingering(desk.busy).orEmpty(), style = MaterialTheme.typography.bodyMedium, color = c.onSecondaryContainer, modifier = Modifier.padding(start = 14.dp))
                    }
                }
                AnimatedVisibility(desk.lacking != null, enter = expandVertically(Motion.intSizeSmooth) + fadeIn(Motion.effects()), exit = shrinkVertically(Motion.intSizeSmooth) + fadeOut(Motion.effects())) {
                    val clip = LocalClipboardManager.current
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(rounded(20.dp)).background(c.secondaryContainer).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
                        val name = app.maket.ui.components.lingering(desk.lacking).orEmpty()
                        Text(tr("“$name” has a window, but its page, ui.html, didn’t come with the code. Copy that block of the answer, too.", "У «$name» есть окно, но его страница, ui.html, вместе с кодом не пришла. Скопируйте из ответа и этот блок."), style = MaterialTheme.typography.bodyMedium, color = c.onSecondaryContainer)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { desk.lacking = null }) { Text(tr("Later", "Позже")) }
                            TextButton(onClick = {
                                val t = runCatching { clip.getText()?.text }.getOrNull().orEmpty()
                                desk.take(tr("Reading…", "Читаем…")) { kotlinx.coroutines.withContext(Dispatchers.Default) { PluginReader.text(t, "text") } }
                            }) { Text(tr("Paste ui.html", "Вставить ui.html")) }
                        }
                    }
                }
                AnimatedVisibility(desk.trouble != null, enter = expandVertically(Motion.intSizeSmooth) + fadeIn(Motion.effects()), exit = shrinkVertically(Motion.intSizeSmooth) + fadeOut(Motion.effects())) {
                    Text(
                        app.maket.ui.components.lingering(desk.trouble).orEmpty(), style = MaterialTheme.typography.bodyMedium, color = c.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp).clip(rounded(20.dp)).background(c.errorContainer).padding(16.dp),
                    )
                }
                androidx.compose.animation.AnimatedContent(desk.page, transitionSpec = { fadeIn(Motion.effects()) togetherWithFade fadeOut(Motion.effects()) }, label = "plugins") { page ->
                    when (page) { 0 -> ListPage(state, desk); 1 -> AddPage(desk); else -> MakePage(state, desk) }
                }
            }
        }
    }
}
private infix fun androidx.compose.animation.EnterTransition.togetherWithFade(o: androidx.compose.animation.ExitTransition) = androidx.compose.animation.ContentTransform(this, o)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginRow(state: EditorState, desk: PluginDesk, p: Plugin) {
    val c = MaterialTheme.colorScheme
    val commands = remember(p) { desk.commandsOf(p) }
    var menu by remember { mutableStateOf(false) }
    var spread by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run(k: app.maket.plugins.PluginCommand?) { desk.open = false; desk.start(p, k) }
    Column(Modifier.fillMaxWidth()) {
    SegmentedItem(
        p.name, icon = iconOf(p.sample),
        supporting = p.manifest.about.ifBlank { null } ?: when { p.folder.isNotEmpty() -> tr("From the folder ", "Из папки ") + p.folder.replace('\\', '/').trimEnd('/').substringAfterLast('/'); p.from.startsWith("github") -> p.from; p.made -> tr("Made here", "Сделан здесь"); else -> null },
        onClick = { if (commands.size > 1) spread = !spread else run(commands.firstOrNull()) }, haptic = Haptic.CLICK,
        trailing = {
            if (commands.size > 1) {
                val turn by animateFloatAsState(if (spread) 180f else 0f, Motion.spatial(), label = "spread")
                Icon(Icons.Outlined.ExpandMore, null, Modifier.graphicsLayer { rotationZ = turn }, tint = c.onSurfaceVariant)
            }
            Box {
                TipIconButton(Icons.Outlined.MoreVert, tr("More", "Ещё"), onClick = { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    @Composable fun line(t: String, i: ImageVector, go: () -> Unit) = DropdownMenuItem(text = { Text(t) }, leadingIcon = { Icon(i, null) }, onClick = { menu = false; go() })
                    if (p.sample.isNotEmpty()) line(tr("Make my own of it", "Сделать свой на его основе"), Icons.Outlined.Edit) { val n = PluginSamples.begin(p.sample, p.name + tr(" (mine)", " (мой)")); PluginStore.save(n); desk.open = false; desk.edit(n.id) }
                    else {
                        line(tr("Edit the code", "Изменить код"), Icons.Outlined.Code) { desk.open = false; desk.edit(p.id) }
                        line(tr("Rename", "Переименовать"), Icons.Outlined.Edit) { renaming = true }
                    }
                    line(tr("Share as .zip", "Поделиться .zip"), Icons.Outlined.IosShare) { scope.launch { sharePlugin(state, p) } }
                    if (p.sample.isEmpty()) line(tr("Remove", "Удалить"), Icons.Outlined.DeleteOutline) { removing = true }
                }
            }
        },
    )
        if (commands.size > 1) AnimatedVisibility(spread, enter = expandVertically(Motion.intSizeSmooth) + fadeIn(Motion.effects()), exit = shrinkVertically(Motion.intSizeSmooth) + fadeOut(Motion.effects())) {
            FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                commands.forEach { k -> TonalChip(false, { Haptics.play(Haptic.CLICK); run(k) }, { Text(k.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }) }
            }
        }
    }
    if (removing) ConfirmDialog(tr("Remove “${p.name}”?", "Удалить «${p.name}»?"), tr("The plugin and what it keeps on this device will be gone. What it made in designs stays.", "Плагин и его данные на этом устройстве исчезнут. То, что он сделал в дизайнах, останется."), tr("Remove", "Удалить"), { PluginStore.remove(p.id) }, { removing = false })
    if (renaming) RenameDialog(tr("Name of the plugin", "Название плагина"), p.name, { PluginStore.save(p.renamed(it.trim())); renaming = false }, { renaming = false })
}

private suspend fun sharePlugin(state: EditorState, p: Plugin) {
    val bytes = kotlinx.coroutines.withContext(Dispatchers.Default) { PluginReader.pack(p) }
    val name = PluginReader.fileName(p) + ".zip"
    if (app.maket.platform.isDesktopPlatform) app.maket.platform.exportFile(name, bytes, "application/zip").let { state.toast(if (it != null) tr("Saved: $it", "Сохранено: $it") else tr("Couldn’t save the file", "Не удалось сохранить файл")) }
    else app.maket.platform.shareFile(name, bytes, "application/zip")
}

@Composable
private fun ListPage(state: EditorState, desk: PluginDesk) {
    val c = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val ready = remember(app.maket.ui.I18n.ru) { PluginSamples.ready.map(PluginSamples::of) }
    fun fits(p: Plugin) = query.isBlank() || p.name.contains(query.trim(), true) || p.manifest.about.contains(query.trim(), true)
    val mine = PluginStore.all.sortedByDescending { maxOf(it.used, it.added) }.filter(::fits)
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth().sheetWindow(scroll).verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (PluginStore.all.size > 6) OutlinedTextField(
            query, { query = it }, singleLine = true, shape = CircleShape, leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text(tr("Find a plugin", "Найти плагин")) },
            trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, tr("Clear", "Очистить")) } }) else null, modifier = Modifier.fillMaxWidth(),
        )
        desk.run?.takeIf { !it.over }?.let { r ->
            Row(Modifier.fillMaxWidth().clip(rounded(24.dp)).background(c.secondaryContainer).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PlayArrow, null, tint = c.onSecondaryContainer)
                Text(tr("At work: ", "Работает: ") + r.plugin.name, style = MaterialTheme.typography.titleSmall, color = c.onSecondaryContainer, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
                FilledTonalButton(onClick = { desk.stop() }) { Text(tr("Stop", "Остановить"), maxLines = 1) }
            }
        }
        if (mine.isNotEmpty()) SegmentedGroup(title = tr("Yours", "Ваши"), color = c.surfaceBright, topDivider = false) { mine.forEach { p -> item { androidx.compose.runtime.key(p.id) { PluginRow(state, desk, p) } } } }
        val some = ready.filter(::fits)
        if (some.isNotEmpty()) SegmentedGroup(title = tr("Ready to use", "Готовые"), color = c.surfaceBright) { some.forEach { p -> item { androidx.compose.runtime.key(p.id) { PluginRow(state, desk, p) } } } }
        if (mine.isEmpty() && some.isEmpty()) Text(tr("Nothing found", "Ничего не нашлось"), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(8.dp))
        if (desk.run?.console?.isNotEmpty() == true) TextButton(onClick = { desk.console = true }) { Icon(Icons.Outlined.Terminal, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Console of the last run", "Консоль последнего запуска")) }
    }
}

@Composable
private fun AddPage(desk: PluginDesk) {
    val c = MaterialTheme.colorScheme
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var pasting by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var link by remember { mutableStateOf(runCatching { clip.getText()?.text }.getOrNull()?.trim()?.takeIf { it.length < 400 && Regex("^https?://(\\w+\\.)*github(usercontent)?\\.com/\\S+$").matches(it) }.orEmpty()) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth().sheetWindow(scroll).verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Way(Icons.Outlined.UploadFile, tr("Files of the plugin", "Файлы плагина"), tr("One code.js will do; or a .zip, or manifest.json, code.js and ui.html together", "Хватит одного code.js; можно .zip или вместе manifest.json, code.js и ui.html"), {
            scope.launch {
                val f = app.maket.platform.pickAnyFiles(listOf("*/*")); if (f.isEmpty()) return@launch
                desk.take(tr("Reading…", "Читаем…")) { PluginReader.read(f, f.first().first) }
            }
        })
        if (pluginFolders) Way(Icons.Outlined.FolderOpen, tr("A folder on the computer", "Папка на компьютере"), tr("It is read anew each time the plugin runs: good for writing one in a code editor", "Читается заново при каждом запуске — удобно, когда плагин пишется в редакторе кода"), {
            scope.launch {
                val path = pickPluginFolder() ?: return@launch
                desk.take(tr("Reading…", "Читаем…")) { PluginReader.read(readPluginFolder(path).orEmpty(), path, path) }
            }
        })
        fun paste(t: String) = desk.take(tr("Reading…", "Читаем…")) { kotlinx.coroutines.withContext(Dispatchers.Default) { PluginReader.text(t, "text") } }
        Way(Icons.Outlined.ContentPaste, tr("Paste the code", "Вставить код"), tr("Just the code, or an AI’s whole answer: the files are found in it", "Просто код или ответ ИИ целиком: файлы найдутся сами"), {
            val t = runCatching { clip.getText()?.text }.getOrNull().orEmpty()
            if (!pasting && "figma" in t && t.length > 40) paste(t) else pasting = !pasting
        }) {
            AnimatedVisibility(pasting, enter = expandVertically(Motion.intSizeSmooth) + fadeIn(Motion.effects()), exit = shrinkVertically(Motion.intSizeSmooth) + fadeOut(Motion.effects())) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(text, { text = it }, shape = rounded(16.dp, 4.dp), label = { Text(tr("Code", "Код")) }, minLines = 3, maxLines = 8, textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp), modifier = Modifier.fillMaxWidth())
                    Button(onClick = { paste(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(tr("Add", "Добавить")) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(rounded(20.dp)).background(c.surfaceBright).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fun go() { if (link.isNotBlank()) desk.take(tr("Fetching…", "Скачиваем…")) { say -> PluginReader.link(link, say) } }
            OutlinedTextField(
                link, { link = it.trim() }, singleLine = true, shape = rounded(16.dp, 4.dp), leadingIcon = { Icon(Icons.Outlined.Link, null) }, label = { Text(tr("Link", "Ссылка")) },
                supportingText = { Text(tr("GitHub, Gist, or a .zip or .js file", "GitHub, Gist или файл .zip либо .js")) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { go() }, modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = ::go, enabled = link.isNotBlank() && desk.busy == null, modifier = Modifier.fillMaxWidth()) { Text(tr("Fetch", "Скачать")) }
        }
        Text(tr("Plugins for Figma work here as they are: the same manifest.json and the same figma.* code. Figma itself doesn’t give out the code of its Community plugins, so take one from where its author keeps it — mostly GitHub. A plugin sees the open design and the internet, nothing else on the device: add those you trust.",
            "Плагины для Figma работают здесь как есть: тот же manifest.json и тот же код figma.*. Сама Figma код плагинов из Community не отдаёт, поэтому берите их там, где их выложил автор, — обычно на GitHub. Плагин видит открытый дизайн и интернет, но больше ничего на устройстве: добавляйте те, которым доверяете."),
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
private fun MakePage(state: EditorState, desk: PluginDesk) {
    val c = MaterialTheme.colorScheme
    val clip = LocalClipboardManager.current
    var wish by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth().sheetWindow(scroll).verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(rounded(24.dp)).background(c.surfaceBright).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = c.primary)
                Text(tr("With an AI, without any code of yours", "С помощью ИИ, без кода"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
            }
            OutlinedTextField(wish, { wish = it; copied = false }, shape = rounded(16.dp, 4.dp), minLines = 2, maxLines = 6, label = { Text(tr("What should the plugin do?", "Что должен делать плагин?")) },
                placeholder = { Text(tr("Say, number all chosen frames", "Например, пронумеровать выделенные фреймы")) }, modifier = Modifier.fillMaxWidth())
            @Composable fun step(n: Int, t: String) = Row { Text("$n", style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.width(24.dp)); Text(t, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.weight(1f)) }
            step(1, tr("Copy the request: everything an AI has to know about plugins is in it already.", "Скопируйте запрос: в нём уже есть всё, что ИИ нужно знать о плагинах."))
            step(2, tr("Send it to any AI: Claude, ChatGPT, Gemini…", "Отправьте его любому ИИ: Claude, ChatGPT, Gemini…"))
step(3, tr("Copy the whole answer (or just the code.js block) and paste it here. If it gave files, choose them under “Add”", "Скопируйте ответ целиком (или только блок code.js) и вставьте сюда. Если он дал файлы — выберите их на вкладке «Добавить»") +
                (if (app.maket.platform.isDesktopPlatform) tr(" or drop them on the canvas.", " или перетащите на холст.") else "."))
            Button(onClick = {
                clip.setText(AnnotatedString(PluginSamples.promptForAi(wish)))
                copied = true; Haptics.play(Haptic.CONFIRM)
            }, modifier = Modifier.fillMaxWidth()) { Icon(if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (copied) tr("Copied", "Скопировано") else tr("Copy the request", "Скопировать запрос"), maxLines = 1) }
            FilledTonalButton(onClick = {
                val t = runCatching { clip.getText()?.text }.getOrNull().orEmpty()
                if (t.isBlank()) desk.trouble = tr("The clipboard is empty: copy the AI’s answer first.", "Буфер обмена пуст: сначала скопируйте ответ ИИ.")
                else if (t.trimEnd().startsWith(PluginSamples.rulesForAi().take(200))) desk.trouble = tr("This is the request itself: send it to an AI and copy its answer.", "Это сам запрос: отправьте его ИИ и скопируйте ответ.")
                else desk.take(tr("Reading…", "Читаем…")) { kotlinx.coroutines.withContext(Dispatchers.Default) { PluginReader.text(t, "text") } }
            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.ContentPasteGo, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Paste the answer", "Вставить ответ"), maxLines = 1) }
        }
        fun begin(sample: String) { val p = PluginSamples.begin(sample, tr("My plugin", "Мой плагин")); PluginStore.save(p); desk.open = false; desk.edit(p.id) }
        Text(tr("Write it yourself", "Написать самому"), style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
        Way(Icons.Outlined.Code, tr("Just a code", "Только код"), tr("Does its work at once when it is run", "Запустили — и он сразу делает дело"), { begin("blank") })
        Way(Icons.Outlined.Dashboard, tr("With a window", "С окном"), tr("A page with buttons and fields (HTML) beside the code", "Страница с кнопками и полями (HTML) рядом с кодом"), { begin("window") })
        Text(tr("Each of the ready plugins can be a beginning, too: ⋮ → Make my own of it.", "Любой готовый плагин тоже можно взять за основу: ⋮ → «Сделать свой на его основе»."), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

/** Several came at once. */
@Composable
private fun FoundDialog(desk: PluginDesk, l: List<Plugin>) {
    var on by remember(l) { mutableStateOf(if (l.size <= 5) l.indices.toSet() else emptySet()) }
    val c = MaterialTheme.colorScheme
    AnimatedDialog(onDismissRequest = { desk.found = null }) {
        DialogCard(tr("Plugins found: ${l.size}", "Нашлось плагинов: ${l.size}"), icon = Icons.Outlined.Extension, buttons = {
            TextButton(onClick = { desk.found = null }) { Text(tr("Cancel", "Отмена")) }
            Button(onClick = { desk.add(on.sorted().map { l[it] }) }, enabled = on.isNotEmpty()) { Text(if (on.isEmpty()) tr("Add", "Добавить") else tr("Add ${on.size}", "Добавить ${on.size}")) }
        }) {
            Column {
                Row(Modifier.fillMaxWidth().clip(rounded(12.dp)).clickable { on = if (on.size == l.size) emptySet() else l.indices.toSet() }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(on.size == l.size, null, Modifier.padding(12.dp)); Text(tr("All", "Все"), style = MaterialTheme.typography.titleSmall)
                }
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    l.forEachIndexed { i, p ->
                        Row(Modifier.fillMaxWidth().clip(rounded(12.dp)).clickable { Haptics.play(Haptic.TICK); on = if (i in on) on - i else on + i }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(i in on, null, Modifier.padding(12.dp))
                            Text(p.name, style = MaterialTheme.typography.bodyLarge, color = c.onSurface, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- what it says

@Composable
private fun Lines(r: PluginRun, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    LaunchedEffect(r.console.size) { if (r.console.isNotEmpty() && (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= r.console.size - 12) list.scrollToItem(r.console.size - 1) else if (list.firstVisibleItemIndex == 0 && r.console.size < 8) list.scrollToItem((r.console.size - 1).coerceAtLeast(0)) }
    SelectionContainer(modifier) {
        LazyColumn(state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
            itemsIndexed(r.console) { _, l ->
                val (back, ink) = when (l.level) { "error" -> c.errorContainer.copy(alpha = 0.6f) to c.onErrorContainer; "warn" -> c.secondaryContainer to c.onSecondaryContainer; else -> androidx.compose.ui.graphics.Color.Transparent to c.onSurface }
                Text(l.text.take(20_000), color = ink, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth().background(back).padding(horizontal = 16.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable
private fun ConsoleSheet(state: EditorState, desk: PluginDesk, r: PluginRun) {
    val c = MaterialTheme.colorScheme
    val clip = LocalClipboardManager.current
    FloatingSheet(onDismissRequest = { desk.console = false }, halfFraction = 0.6f) {
        val c = MaterialTheme.colorScheme // (those of the sheet)
        app.maket.ui.components.SheetTitle(
            r.plugin.name, lineColor = if (r.failed != null) c.error else androidx.compose.ui.graphics.Color.Unspecified,
            line = when { r.failed != null -> tr("It has stopped at a mistake", "Остановился на ошибке"); !r.over -> tr("At work", "Работает"); else -> tr("It has done its work", "Закончил работу") },
        )
        if (r.console.isEmpty()) Text(tr("The console is empty. What the plugin writes with console.log comes here.", "Консоль пуста. Здесь появляется то, что плагин пишет через console.log."), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        else Lines(r, Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 16.dp).clip(rounded(20.dp)).background(c.surfaceBright))
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val mine = PluginStore.find(r.plugin.id) != null
            if (r.failed != null) FilledTonalButton(onClick = { clip.setText(AnnotatedString(desk.forAi(r))); Haptics.play(Haptic.CONFIRM); state.toast(tr("Copied: paste it to an AI, then its answer into Plugins → Make", "Скопировано: отправьте ИИ, а его ответ вставьте в «Плагины → Создать»")); desk.console = false }, Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Copy the mistake for an AI", "Скопировать ошибку для ИИ"), maxLines = 1)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mine) FilledTonalButton(onClick = { desk.console = false; desk.edit(r.plugin.id, lineOf(r)) }, Modifier.weight(1f)) { Text(tr("Code", "Код"), maxLines = 1) }
                Button(onClick = { desk.console = false; desk.again() }, Modifier.weight(1f)) { Text(tr("Run again", "Запустить снова"), maxLines = 1) }
            }
        }
    }
}
private fun lineOf(r: PluginRun): Int = r.failed?.let { Regex("\\(([\\w./-]+):(\\d+)\\)$").find(it)?.takeIf { m -> m.groupValues[1].substringAfterLast('/') == r.plugin.manifest.main?.substringAfterLast('/') }?.groupValues?.get(2)?.toIntOrNull() } ?: 0

// ---------------------------------------------------------------- writing one here

@Composable
private fun PluginEditor(state: EditorState, desk: PluginDesk, id: String) {
    val c = MaterialTheme.colorScheme
    val p = PluginStore.find(id) ?: return
    val clip = LocalClipboardManager.current
    // The code first, then its pages, the manifest last
    val names = p.files.keys.sortedBy { when { it == p.manifest.main -> 0; it.endsWith("html") -> 1; it == "manifest.json" -> 3; else -> 2 } }
    var file by remember { mutableStateOf(names.first()) }
    if (file !in p.files) file = names.first()
    val texts = remember { mutableStateMapOf<String, TextFieldValue>() }
    val pasts = remember { HashMap<String, CodeHistory>() }
    val focus = remember { FocusRequester() }
    var menu by remember { mutableStateOf(false) }
    var snippets by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var wrap by remember { mutableStateOf(true) }
    var bad by remember { mutableStateOf(false) }
    fun textOf(f: String) = texts[f] ?: TextFieldValue(p.files[f].orEmpty(), TextRange(if (f == p.manifest.main && desk.line > 0) p.files[f].orEmpty().let { t -> var k = 0; repeat(desk.line - 1) { k = t.indexOf('\n', k).let { n -> if (n < 0) k else n + 1 } }; k } else 0))
    val value = textOf(file)
    val past = pasts.getOrPut(file) { CodeHistory() }
    val scope = rememberCoroutineScope()

    fun kept(): Plugin {
        val now = PluginStore.find(id) ?: p
        val files = now.files + texts.filterKeys { it in now.files }.mapValues { it.value.text }
        if (files == now.files) return now
        // (a manifest that can't be read just now, half written, waits; one read from a folder is the person's own copy from here on)
        val m = files["manifest.json"]?.let { app.maket.plugins.PluginManifest.read(it) }
        bad = m?.main == null || m.main !in files
        val good = if (bad) files + ("manifest.json" to now.files["manifest.json"].orEmpty()) else files
        return now.copy(files = good, made = true, folder = "").also { PluginStore.save(it) }
    }
    val save = rememberUpdatedState { kept() }
    LaunchedEffect(value.text) { if (texts.isNotEmpty()) { delay(500); kept() } }
    DisposableEffect(Unit) { onDispose { if (PluginStore.find(id) != null) save.value() } }
    fun set(v: TextFieldValue) { if (v.text != value.text) past.record(value, v); texts[file] = v }
    fun run() { val now = kept(); Haptics.play(Haptic.CLICK); desk.edit(null); desk.start(now, desk.commandsOf(now).firstOrNull()) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TipIconButton(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад"), onClick = { desk.edit(null) })
            Column(Modifier.weight(1f).clip(rounded(12.dp)).clickable { renaming = true }.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (bad) tr("manifest.json can’t be read", "manifest.json не читается") else tr("Plugin", "Плагин"), style = MaterialTheme.typography.labelMedium, color = if (bad) c.error else c.onSurfaceVariant, maxLines = 1)
            }
            TipIconButton(Icons.AutoMirrored.Outlined.Undo, tr("Undo", "Отменить"), onClick = { past.undo(value)?.let { texts[file] = it } }, enabled = past.canUndo)
            TipIconButton(Icons.AutoMirrored.Outlined.Redo, tr("Redo", "Повторить"), onClick = { past.redo(value)?.let { texts[file] = it } }, enabled = past.canRedo)
            Box {
                TipIconButton(Icons.Outlined.MoreVert, tr("More", "Ещё"), onClick = { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    @Composable fun line(t: String, i: ImageVector, go: () -> Unit) = DropdownMenuItem(text = { Text(t) }, leadingIcon = { Icon(i, null) }, onClick = { menu = false; go() })
                    if (p.manifest.ui.isEmpty()) line(tr("Add a window", "Добавить окно"), Icons.Outlined.Dashboard) {
                        kept()
                        val now = PluginStore.find(id) ?: return@line
                        val json = kotlinx.serialization.json.JsonObject(now.manifest.json + ("ui" to JsonPrimitive("ui.html")))
                        PluginStore.save(now.copy(files = now.files + ("ui.html" to PluginSamples.of("window").html) + ("manifest.json" to kotlinx.serialization.json.Json { prettyPrint = true }.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), json))))
                        texts.remove("manifest.json"); file = "ui.html"
                        state.toast(tr("Open it with figma.showUI(__html__)", "Откройте его в коде: figma.showUI(__html__)"))
                    }
                    line(tr("Paste an AI’s answer", "Вставить ответ ИИ"), Icons.Outlined.ContentPasteGo) {
                        val t = runCatching { clip.getText()?.text }.getOrNull().orEmpty()
                        scope.launch {
                            val f = kotlinx.coroutines.withContext(Dispatchers.Default) { runCatching { PluginReader.text(t, "text") }.getOrNull() }
                            val n = f?.plugins?.firstOrNull()
                            if (n == null) state.toast(f?.trouble ?: tr("There is no plugin in the clipboard", "В буфере обмена нет плагина"))
                            else { val was = PluginStore.find(id) ?: return@launch; texts.clear(); pasts.clear(); PluginStore.save(was.copy(files = (if (n.manifest.ui.isEmpty() && was.manifest.ui.isNotEmpty()) was.files + n.files.filterKeys { it != "manifest.json" } else n.files), made = true, folder = "")); state.toast(tr("The code is replaced", "Код заменён")) }
                        }
                    }
                    line(tr("Copy everything for an AI", "Скопировать всё для ИИ"), Icons.Outlined.AutoAwesome) {
                        val now = kept()
                        clip.setText(AnnotatedString(PluginSamples.rulesForAi() + "\n" + tr("Here is a plugin that works already. Change it as I ask and give the whole files again.\n", "Вот уже готовый плагин. Измени его, как я прошу, и пришли файлы целиком заново.\n") +
                            now.files.entries.joinToString("") { (k, v) -> "\n$k\n```${when (k.substringAfterLast('.')) { "json" -> "json"; "html" -> "html"; else -> "js" }}\n${v.trimEnd()}\n```\n" } + "\n" + tr("What to change: ", "Что изменить: ")))
                        state.toast(tr("Copied", "Скопировано"))
                    }
                    line(tr("Share as .zip", "Поделиться .zip"), Icons.Outlined.IosShare) { scope.launch { sharePlugin(state, kept()) } }
                    line(if (wrap) tr("Don’t wrap lines", "Не переносить строки") else tr("Wrap lines", "Переносить строки"), Icons.Outlined.TextFields) { wrap = !wrap }
                    line(tr("Remove", "Удалить"), Icons.Outlined.Delete) { desk.edit(null); PluginStore.remove(id) }
                }
            }
            Button(onClick = ::run, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 18.dp), modifier = Modifier.padding(start = 4.dp, end = 8.dp)) { Icon(Icons.Outlined.PlayArrow, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Run", "Пуск"), maxLines = 1) }
        }
        ConnectedToggle(names.map { it.substringAfterLast('/') }, names.indexOf(file), { file = names[it] }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), height = 40.dp)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp).clip(rounded(20.dp)).background(c.surfaceContainerLowest).clickable(interactionSource = null, indication = null) { runCatching { focus.requestFocus() } }) {
            // (a code that was put together by a machine is one endless line that a field for typing would choke on)
            if (value.text.length > 150_000) Text(tr("This file was put together by a build and is too long to be changed by hand (${value.text.length / 1024} KB). The plugin works as it is; change it where its source is.", "Этот файл собран автоматически и слишком длинный для правки вручную (${value.text.length / 1024} КБ). Плагин работает как есть; меняйте его там, где лежат исходники."),
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.align(Alignment.Center).padding(32.dp))
            else androidx.compose.runtime.key(file) { CodeArea(value, { texts[file] = it }, file.endsWith("html"), wrap, past, focus, Modifier.fillMaxSize(), script = !file.endsWith("html") && !file.endsWith("css")) }
        }
        val r = desk.run?.takeIf { it.plugin.id == id && it.console.isNotEmpty() }
        if (r != null) Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp).clip(rounded(16.dp)).background(if (r.failed != null) c.errorContainer else c.surfaceContainerHigh).clickable { desk.console = true }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Terminal, null, Modifier.size(18.dp), tint = if (r.failed != null) c.onErrorContainer else c.onSurfaceVariant)
            Text((r.failed ?: r.console.last().text).lineSequence().first(), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = if (r.failed != null) c.onErrorContainer else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
        }
        Box {
            CodeKeys(onKey = { k -> set(insertText(value, k)); runCatching { focus.requestFocus() } }, onIndent = { out -> set(indentLines(value, out)) }, onSnippets = { snippets = true },
                keys = listOf("(", ")", "{", "}", "[", "]", "=", "=>", ".", ",", ";", ":", "'", "\"", "`", "/", "+", "-", "*", "&&", "!", "?", "<", ">"))
            DropdownMenu(snippets, { snippets = false }) {
                (if (file.endsWith("html")) codeSnippets(true).take(8) else pluginSnippets).forEach { (label, code) -> DropdownMenuItem(text = { Text(label) }, onClick = { snippets = false; set(insertText(value, code)); runCatching { focus.requestFocus() } }) }
            }
        }
    }
    if (renaming) RenameDialog(tr("Name of the plugin", "Название плагина"), p.name, { n -> texts.remove("manifest.json"); PluginStore.save(kept().renamed(n.trim())); renaming = false }, { renaming = false })
}

private val pluginSnippets: List<Pair<String, String>> get() = listOf(
    tr("What is selected", "Что выделено") to "for (const node of figma.currentPage.selection) {\n  |\n}",
    tr("A rectangle", "Прямоугольник") to "const box = figma.createRectangle()\nbox.resize(100, 100)\nbox.fills = [{ type: 'SOLID', color: { r: 0.4, g: 0.3, b: 1 } }]\n|",
    tr("A text", "Текст") to "await figma.loadFontAsync({ family: 'Inter', style: 'Regular' })\nconst text = figma.createText()\ntext.characters = '|'",
    tr("A frame with auto layout", "Фрейм с автолэйаутом") to "const frame = figma.createFrame()\nframe.layoutMode = 'VERTICAL'\nframe.itemSpacing = 12\n|",
    tr("A message", "Сообщение") to "figma.notify('|')",
    tr("All texts of the page", "Все тексты страницы") to "for (const text of figma.currentPage.findAllWithCriteria({ types: ['TEXT'] })) {\n  |\n}",
    tr("Open the window", "Открыть окно") to "figma.showUI(__html__, { width: 320, height: 240, themeColors: true })\nfigma.ui.onmessage = message => {\n  |\n}",
    tr("Finish", "Закончить") to "figma.closePlugin()|",
)
