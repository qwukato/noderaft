// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import app.maket.ui.components.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.FloatingActionButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Tune
import app.maket.ui.components.DropdownMenu
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.platform.isDesktopPlatform
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.icons.MaketIcons
import app.maket.ui.icons.filledForm
import app.maket.ui.pressScale
import app.maket.ui.tr

fun Tool.icon(): ImageVector = when (this) {
    Tool.SELECT -> MaketIcons.Move
    Tool.HAND -> MaketIcons.Hand
    Tool.FRAME -> MaketIcons.Frame
    Tool.RECT -> MaketIcons.Rectangle
    Tool.ELLIPSE -> MaketIcons.Ellipse
    Tool.LINE -> MaketIcons.Line
    Tool.ARROW -> MaketIcons.Arrow
    Tool.POLYGON -> MaketIcons.Polygon
    Tool.STAR -> MaketIcons.Star
    Tool.TEXT -> MaketIcons.Text
    Tool.PEN -> MaketIcons.Pen
    Tool.PENCIL -> MaketIcons.Pencil
}

fun Tool.tooltip(): String = if (shortcut.isEmpty() || !isDesktopPlatform) label else "$label  $shortcut"

fun Tool.hint(): String = when (this) {
    Tool.SELECT -> tr("Tap to select, drag to move", "Нажмите, чтобы выбрать, тяните, чтобы двигать")
    Tool.HAND -> tr("Drag to move around the canvas", "Тяните, чтобы двигать холст")
    Tool.FRAME -> tr("Drag to draw a frame (a screen)", "Протяните — фрейм (экран)")
    Tool.RECT, Tool.ELLIPSE, Tool.POLYGON, Tool.STAR -> tr("Drag to draw · tap for 100×100", "Протяните — фигура, нажатие — 100×100")
    Tool.LINE, Tool.ARROW -> tr("Drag from start to end", "Протяните от начала до конца")
    Tool.TEXT -> tr("Tap where the text should go", "Нажмите, где должен быть текст")
    Tool.PEN -> tr("Tap to add points, tap the first to close", "Ставьте точки, первая — замкнуть")
    Tool.PENCIL -> if (app.maket.platform.isDesktopPlatform) tr("Draw freely, holding the mouse button", "Рисуйте, удерживая кнопку мыши") else tr("Draw freely with your finger", "Рисуйте пальцем")
}

/** Developer mode is on: Expressive tints chosen tools and the FAB with tertiary. */
val LocalDevAccent = androidx.compose.runtime.compositionLocalOf { false }

/** Round M3 tool button. The selected tool gets a filled circle that pops in with a spring. */
@Composable
fun ToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, size: Dp = 48.dp) {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) { M3ToolButton(icon, label, selected, onClick, size); return }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // As in the M3 Expressive floating toolbar: the chosen tool sits in a 48 dp secondary-container circle (the full
    // height of the toolbar's content) with its icon filled
    // The selection takes the colour of the mode: secondary while designing, tertiary in developer mode
    val dev = LocalDevAccent.current
    val bg by animateColorAsState(if (!selected) Color.Transparent else if (dev) colors.tertiaryContainer else colors.secondaryContainer, Motion.fastEffects(), label = "tbb")
    val fg by animateColorAsState(if (!selected) colors.onSurfaceVariant else if (dev) colors.onTertiaryContainer else colors.onSecondaryContainer, Motion.fastEffects(), label = "tbf")
    // The selected container grows out of the icon on the fast spatial spring
    val grow by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0.6f, Motion.fastSpatial(), label = "tbg")
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(48.dp).drawBehind { drawCircle(bg, radius = this.size.minDimension / 2f * grow) }.clip(CircleShape)
                    .clickable(interactionSource = interaction, indication = ripple()) { Haptics.play(Haptic.TICK); onClick() },
                contentAlignment = Alignment.Center,
            ) {
                // Chosen: the icon turns filled, cross-fading as Material's own selected icons do
                androidx.compose.animation.Crossfade(selected, animationSpec = Motion.fastEffects(), label = "tbi") { on ->
                    Icon(if (on) icon.filledForm() else icon, contentDescription = label, tint = fg, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

/**
 * Material 3 toggle icon button: a 48 dp target with a 40 dp round state layer; the chosen tool is filled with
 * secondary container (no bounce, no shape change).
 */
@Composable
private fun M3ToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) colors.secondaryContainer else Color.Transparent, Motion.effects(), label = "m3tb")
    val fg by animateColorAsState(if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant, Motion.effects(), label = "m3tf")
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(bg)
                    .clickable { Haptics.play(Haptic.TICK); onClick() },
                contentAlignment = Alignment.Center,
            ) {
                // Chosen: the icon turns filled, cross-fading as Material's own selected icons do
                androidx.compose.animation.Crossfade(selected, animationSpec = Motion.fastEffects(), label = "tbi") { on ->
                    Icon(if (on) icon.filledForm() else icon, contentDescription = label, tint = fg, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

private sealed interface ToolItem {
    data class T(val tool: Tool) : ToolItem
    data object Cursor : ToolItem
    data object Shapes : ToolItem
    data object Draw : ToolItem
    data object Divider : ToolItem
    data object Image : ToolItem
}

private fun toolItems(expanded: Boolean): List<ToolItem> = listOfNotNull(
    ToolItem.Cursor,
    if (expanded) ToolItem.T(Tool.HAND) else null,
    ToolItem.T(Tool.FRAME),
    ToolItem.Shapes,
    ToolItem.T(Tool.TEXT),
    ToolItem.Draw,
    ToolItem.Divider,
    ToolItem.Image,
)

/** A tool button that holds a group of tools (its variants show above the bar when it is chosen). */
@Composable
private fun GroupToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box {
        ToolButton(icon, label, selected, onClick)
    }
}

/** Shape / drawing variants. Lives in a fixed-height slot above the bar so nothing else moves. */
@Composable
fun ToolVariantsBar(state: EditorState) {
    if (state.tool == Tool.SELECT) {
        Surface(shape = app.maket.ui.theme.floatingBarShape(), color = if (app.maket.ui.theme.isExpressive) MaterialTheme.colorScheme.surfaceContainer else app.maket.ui.theme.chromeColor(), shadowElevation = if (app.maket.ui.theme.isExpressive) 6.dp else 3.dp) {
            Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                SelectMode.entries.forEach { m ->
                    ToolButton(m.icon(), m.label, state.selectMode == m, {
                        state.selectMode = m
                        if (m == SelectMode.VIEW) state.clearSelection()
                        state.cursorVariants = false
                        state.toast(m.label)
                    }, size = 44.dp)
                }
            }
        }
        return
    }
    val tools = if (state.tool in DrawTools) DrawTools else ShapeTools
    SubToolbar(tools, state) { t ->
        if (t != Tool.PEN && state.tool == Tool.PEN) state.finishPen()
        state.tool = t
        if (t in ShapeTools) state.lastShapeTool = t else state.lastDrawTool = t
    }
}

@Composable
private fun SubToolbar(tools: List<Tool>, state: EditorState, onPick: (Tool) -> Unit) {
    Surface(shape = app.maket.ui.theme.floatingBarShape(), color = if (app.maket.ui.theme.isExpressive) MaterialTheme.colorScheme.surfaceContainer else app.maket.ui.theme.chromeColor(), shadowElevation = if (app.maket.ui.theme.isExpressive) 6.dp else 3.dp) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            tools.forEach { t -> ToolButton(t.icon(), t.tooltip(), state.tool == t, { onPick(t) }, size = 44.dp) }
        }
    }
}

@Composable
private fun FadingRow(listState: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier = Modifier, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    val fadeStart by animateFloatAsState(if (listState.canScrollBackward) 1f else 0f, Motion.effects(), label = "fs")
    val fadeEnd by animateFloatAsState(if (listState.canScrollForward) 1f else 0f, Motion.effects(), label = "fe")
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fadingEdges(fadeStart, fadeEnd),
        content = content,
    )
}

/** Fades the left/right edge of scrolling content instead of cutting it hard. */
fun Modifier.fadingEdges(start: Float, end: Float, width: Dp = 28.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val f = width.toPx()
        if (start > 0f) drawRect(
            Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 1f - start), Color.Black), startX = 0f, endX = f),
            size = Size(f, size.height), blendMode = BlendMode.DstIn,
        )
        if (end > 0f) drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - end)), startX = size.width - f, endX = size.width),
            topLeft = Offset(size.width - f, 0f), size = Size(f, size.height), blendMode = BlendMode.DstIn,
        )
    }

/**
 * Bottom bar: an M3 Expressive floating toolbar with a FAB.
 * Nothing selected → tools and "+" (insert). Something selected → quick actions and "✓" (done).
 * Both states live in the same pill, so it cross-fades in place instead of jumping.
 */
@Composable
fun BottomBar(
    state: EditorState,
    expanded: Boolean,
    showSelection: Boolean,
    onInsertImage: () -> Unit,
    onInsert: () -> Unit,
    moreMenu: @Composable androidx.compose.foundation.layout.ColumnScope.(dismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    edgeSwipe: SideDrawerState? = null,
) { androidx.compose.runtime.CompositionLocalProvider(LocalDevAccent provides (app.maket.ui.theme.isExpressive && state.devMode)) {
    val colors = MaterialTheme.colorScheme
    // Both rows' scroll positions live here, so the drawer pull knows whether the visible row is at its start
    val toolsList = rememberLazyListState()
    val selectionList = rememberLazyListState()
    val atStart by rememberUpdatedState(!(if (showSelection) selectionList else toolsList).canScrollBackward)
    val swipeMod = if (edgeSwipe == null) Modifier
        else Modifier
            .pointerInput(edgeSwipe) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    edgeSwipe.armToolbarGesture(atStart)
                }
            }
            .nestedScroll(edgeSwipe.toolbarConnection)
    val done = showSelection || state.editingPathId != null
    // Tools ↔ selection actions ↔ point tools: one bar that morphs between its shapes
    val barContent: @Composable () -> Unit = {
        val pointMode = state.editingPathId != null
        AnimatedContent(
            targetState = if (pointMode) 2 else if (showSelection) 1 else 0,
            // Material 3: a plain cross-fade. Expressive: the new set pops in (scale on the fast spatial spring) while
            // the floating bar stretches to its new width with a little bounce
            transitionSpec = {
                if (Motion.expressive)
                    (fadeIn(Motion.effects()) + scaleIn(Motion.fastSpatial(), initialScale = 0.85f))
                        .togetherWith(fadeOut(Motion.fastEffects()) + scaleOut(Motion.fastSpatial(), targetScale = 0.85f))
                        .using(SizeTransform(clip = false) { _, _ -> Motion.intSizeSpatial })
                else fadeIn(Motion.effects()).togetherWith(fadeOut(Motion.fastEffects())).using(SizeTransform(clip = false) { _, _ -> Motion.intSizeSmooth })
            },
            label = "bar",
        ) { mode ->
            when (mode) {
                2 -> PointToolsRow(state)
                1 -> SelectionActions(state, moreMenu, selectionList)
                else -> ToolsRow(state, expanded, onInsertImage, toolsList)
            }
        }
    }
    // Expressive: "+" opens the M3 Expressive FAB menu (the FAB itself turns into its round, primary close button)
    var fabMenu by remember { mutableStateOf(false) }
    if (done) fabMenu = false
    val fab: @Composable (docked: Boolean) -> Unit = { docked ->
        val fabInteraction = remember { MutableInteractionSource() }
        val menuMode = !docked && fabMenu
        val open by androidx.compose.animation.core.animateFloatAsState(if (menuMode) 1f else 0f, Motion.fastSpatial(), label = "fabm")
        Box {
        FloatingActionButton(
            onClick = {
                Haptics.play(Haptic.CLICK)
                when {
                    state.editingPathId != null -> state.finishPen()
                    showSelection -> state.clearSelection()
                    else -> onInsert()
                }
            },
            // Primary container while designing; Expressive tints it tertiary in developer mode (the colour of the
            // mode you're in); "Done" is primary
            containerColor = animateColorAsState(if (done || menuMode) colors.primary else if (!docked && state.devMode) colors.tertiaryContainer else colors.primaryContainer, Motion.effects(), label = "fabc").value,
            contentColor = animateColorAsState(if (done || menuMode) colors.onPrimary else if (!docked && state.devMode) colors.onTertiaryContainer else colors.onPrimaryContainer, Motion.effects(), label = "fabf").value,
            interactionSource = fabInteraction,
            // M3 Expressive FAB beside a floating toolbar: the standard 56 dp FAB with 16 dp corners, level-3 lift;
            // with its menu open it rounds into the circular close button
            shape = if (docked) androidx.compose.material3.FloatingActionButtonDefaults.shape else RoundedCornerShape(androidx.compose.ui.unit.lerp(16.dp, 28.dp, open.coerceIn(0f, 1f).let { it })),
            elevation = if (docked) androidx.compose.material3.FloatingActionButtonDefaults.bottomAppBarFabElevation() else androidx.compose.material3.FloatingActionButtonDefaults.elevation(),
            modifier = if (docked) Modifier else Modifier.pressScale(fabInteraction, 0.92f),
        ) {
            AnimatedContent(
                targetState = done,
                transitionSpec = {
                    (fadeIn(Motion.effects()) + scaleIn(Motion.fastSpatial(), initialScale = 0.6f))
                        .togetherWith(fadeOut(Motion.effects()) + scaleOut(targetScale = 0.6f))
                },
                label = "fab",
            ) { sel ->
                if (sel) Icon(Icons.Outlined.Check, tr("Done", "Готово"))
                // Toggle FAB (FAB menu): "+" becomes × halfway through, the icon going from 24 to 20 dp
                else Icon(
                    if (open > 0.5f) Icons.Outlined.Close else Icons.Outlined.Add,
                    if (menuMode) tr("Close", "Закрыть") else tr("Insert", "Добавить"),
                    Modifier.size(androidx.compose.ui.unit.lerp(24.dp, 20.dp, open.coerceIn(0f, 1f))),
                )
            }
        }
        }
    }
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3 docked toolbar (the current M3 replacement for the bottom app bar): edge to edge, 64 dp over
        // the navigation bar, surface container, the tools spread evenly and the FAB 16 dp from the end
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 3.dp, modifier = modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).fillMaxHeight().then(swipeMod), contentAlignment = Alignment.CenterStart) { barContent() }
                Spacer(Modifier.width(4.dp))
                fab(true)
            }
        }
        return@CompositionLocalProvider
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints {
            // M3 Expressive floating toolbar with FAB: a 64 dp full-round toolbar (surface container, level 3,
            // 8 dp in from its ends) and the 56 dp FAB 8 dp beside it, both centred on one line
            val maxBar = maxWidth - 56.dp - 8.dp
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Selection actions turn it into the vibrant toolbar (primary container), contextual actions as in
                // M3 Expressive; the tools come back on the standard one
                val barColor by animateColorAsState(if (showSelection) colors.primaryContainer else colors.surfaceContainer, Motion.effects(), label = "barc")
                Surface(shape = CircleShape, color = barColor, contentColor = if (showSelection) colors.onPrimaryContainer else colors.onSurface, shadowElevation = 6.dp, modifier = (if (expanded) Modifier.widthIn(max = maxBar) else Modifier.width(maxBar)).height(64.dp).then(swipeMod)) {
                    Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { barContent() }
                }
                fab(false)
            }
        }
    }
} }

/** Point editing tools in the bottom bar: step through points, delete, open / close, smooth everything. */
@Composable
private fun PointToolsRow(state: EditorState) {
    val n = state.editingPathId?.let { state.nodeMap[it] } ?: return
    val count = n.points.size
    val i = state.editingPoint?.takeIf { it in n.points.indices }
    fun step(d: Int) {
        if (count == 0) return
        Haptics.play(Haptic.TICK)
        val next = ((i ?: if (d > 0) -1 else 0) + d + count) % count
        state.editingPoint = next
        state.editingPoints = setOf(next)
    }
    // Scrolls (with soft edges) on narrow screens instead of squeezing the last buttons
    val ls = androidx.compose.foundation.lazy.rememberLazyListState()
    FadingRow(ls, Modifier.fillMaxHeight()) { item {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        app.maket.ui.components.ConnectedIcons(listOf(
            app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, tr("Previous point", "Предыдущая точка"), enabled = count > 0, onClick = { step(-1) }),
            app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, tr("Next point", "Следующая точка"), enabled = count > 0, onClick = { step(1) }),
        ), height = 48.dp, fill = false, itemWidth = 46.dp)
        app.maket.ui.components.ConnectedIcons(listOf(
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.SelectAll, tr("Pick all points", "Выбрать все точки"), enabled = count > 0, onClick = { state.pickAllPoints() }),
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.Delete, tr("Delete points", "Удалить точки"), danger = true, enabled = state.pickedPoints().isNotEmpty() && count > 2, onClick = { state.deletePickedPoints() }),
            app.maket.ui.components.ConnectedIcon(
                if (n.closed) Icons.Outlined.LinkOff else Icons.Outlined.Link,
                if (n.closed) tr("Open the path", "Разомкнуть") else tr("Close the path", "Замкнуть"),
                selected = n.closed, enabled = count >= 3,
                onClick = { Haptics.play(Haptic.TICK); if (n.closed) state.updateSelected { it.copy(closed = false) } else state.closeEditedPath() },
            ),
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.AutoFixHigh, tr("Smooth all points", "Сгладить все"), enabled = count >= 3, onClick = { state.smoothAllPoints() }),
        ), height = 48.dp, fill = false, itemWidth = 46.dp)
    }
    } }
}

@Composable
private fun ToolsRow(state: EditorState, expanded: Boolean, onInsertImage: () -> Unit, listState: androidx.compose.foundation.lazy.LazyListState) {
    // On a phone, in both designs: just the tools, spread evenly across a bar that doesn't scroll (placing an
    // image lives with the other inserts behind the FAB)
    val m3Phone = !expanded
    // Material 3 bottom app bar on a phone: just the tools, spread evenly across the bar (no divider, no scrolling);
    // placing an image lives with the other inserts behind the FAB
    val items = toolItems(expanded).let { all -> if (m3Phone) all.filter { it != ToolItem.Divider && it != ToolItem.Image } else all }
    if (m3Phone) {
        // Still a scrolling row (that simply fits): its swipes reach the drawer, so a swipe right on the bar pulls
        // the layers out as before
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) { items(items.size) { i -> ToolItemButton(state, items[i], onInsertImage) } }
        return
    }
    FadingRow(listState) {
        items(items.size) { i -> ToolItemButton(state, items[i], onInsertImage) }
    }
}

@Composable
private fun ToolItemButton(state: EditorState, item: ToolItem, onInsertImage: () -> Unit) {
            when (item) {
                is ToolItem.T -> ToolButton(item.tool.icon(), item.tool.tooltip(), state.tool == item.tool, {
                    state.finishPen()
                    state.tool = item.tool
                })
                ToolItem.Cursor -> {
                    val sel = state.tool == Tool.SELECT
                    GroupToolButton(state.selectMode.icon(), state.selectMode.label, sel) {
                        if (sel) state.cursorVariants = !state.cursorVariants
                        else {
                            state.finishPen()
                            state.tool = Tool.SELECT
                        }
                    }
                }
                ToolItem.Shapes -> {
                    val sel = state.tool in ShapeTools
                    val t = if (sel) state.tool else state.lastShapeTool
                    GroupToolButton(t.icon(), tr("Shapes", "Фигуры"), sel) { state.finishPen(); state.tool = t }
                }
                ToolItem.Draw -> {
                    val sel = state.tool in DrawTools
                    val t = if (sel) state.tool else state.lastDrawTool
                    GroupToolButton(t.icon(), tr("Pen & pencil", "Перо и карандаш"), sel) { state.tool = t }
                }
                ToolItem.Divider -> VerticalDivider(Modifier.height(24.dp).padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                ToolItem.Image -> ToolButton(MaketIcons.Image, tr("Place image", "Вставить изображение"), false, onInsertImage)
            }
}

/** Quick actions for the current selection; full properties open only when asked. */
@Composable
private fun SelectionActions(
    state: EditorState,
    moreMenu: @Composable androidx.compose.foundation.layout.ColumnScope.(dismiss: () -> Unit) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val n = state.selectedNodes.firstOrNull()
    FadingRow(listState) {
        item {
            val fill = n?.fills?.firstOrNull { it.visible }?.color ?: n?.strokes?.firstOrNull { it.visible }?.color
            val interaction = remember { MutableInteractionSource() }
            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text(tr("Color", "Цвет")) } },
                state = rememberTooltipState(),
            ) {
                Box(
                    Modifier.size(48.dp).pressScale(interaction, 0.86f).clip(CircleShape)
                        .clickable(interactionSource = interaction, indication = ripple()) {
                            state.openDock(if (n?.fills?.isNotEmpty() == true || n?.type == app.maket.model.NodeType.TEXT) Section.FILL else Section.STROKE)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (fill != null) ColorDot(fill.toColor(), 26.dp) else Icon(MaketIcons.Fill, null, Modifier.size(24.dp))
                }
            }
        }
        item { ToolButton(Icons.Outlined.Tune, tr("Properties", "Свойства"), false, { state.openDock() }) }
        // Prototype: connect this layer to a screen (opens Prototype mode with its interactions)
        item { ToolButton(Icons.Outlined.TouchApp, tr("Prototype", "Прототип"), false, { state.setPrototypeMode(true); state.dockOpen = true }) }
        item { ToolButton(Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), false, { state.duplicate() }) }
        item { ToolButton(Icons.Outlined.Delete, tr("Delete", "Удалить"), false, { state.deleteSelection() }) }
        // Styles after Properties, Duplicate and Delete: a whole look in one tap
        item { ToolButton(Icons.Outlined.Palette, tr("Styles", "Стили"), state.stylesOpen, { state.stylesOpen = true }) }
        item { ToolButton(Icons.Outlined.SelectAll, tr("Select several", "Выбрать несколько"), state.multiSelect, { state.multiSelect = !state.multiSelect }) }
        item { ToolButton(Icons.Outlined.IosShare, tr("Export", "Экспорт"), state.dockOpen && state.dockSection == Section.EXPORT, { state.openDock(Section.EXPORT) }) }
        item {
            var open by remember { mutableStateOf(false) }
            Box {
                ToolButton(Icons.Outlined.MoreHoriz, tr("More actions", "Ещё действия"), open, { open = true })
                app.maket.ui.components.DropdownMenu(
                    expanded = open,
                    onDismissRequest = { open = false },
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) { moreMenu { open = false } }
            }
        }
    }
}


fun SelectMode.icon(): ImageVector = when (this) {
    SelectMode.NORMAL -> MaketIcons.Move
    SelectMode.MULTI -> MaketIcons.MultiSelect
    SelectMode.AREA -> MaketIcons.Marquee
    SelectMode.VIEW -> MaketIcons.View
}
