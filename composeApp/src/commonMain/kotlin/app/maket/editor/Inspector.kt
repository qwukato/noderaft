// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.ui.components.sheetWindow
import app.maket.model.has3d
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Code
import androidx.compose.runtime.key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.derivedStateOf
import app.maket.ui.components.fadingEdges
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import app.maket.ui.components.backSheet
import app.maket.ui.components.coversBottom
import androidx.compose.foundation.lazy.rememberLazyListState
import app.maket.ui.components.meltingRow
import app.maket.ui.components.slidingRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import app.maket.ui.components.LazyRow
import app.maket.ui.components.mouseScrub
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.outlined.AlignHorizontalRight
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.FormatAlignRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlignHorizontalCenter
import androidx.compose.material.icons.outlined.AlignVerticalBottom
import androidx.compose.material.icons.outlined.AlignVerticalCenter
import androidx.compose.material.icons.outlined.AlignVerticalTop
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import app.maket.platform.isDesktopPlatform
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.maket.ui.theme.openerRow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.maket.model.CompPropType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import app.maket.model.AutoLayout
import app.maket.model.Fill
import app.maket.model.FontKind
import app.maket.model.FramePresets
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import app.maket.model.normalized
import app.maket.model.descendantIds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material.icons.outlined.Check
import app.maket.ui.components.DropdownMenuItem
import app.maket.ui.components.DropdownMenu
import androidx.compose.animation.animateContentSize
import app.maket.model.allEffects
import app.maket.model.LayerBlend
import app.maket.model.EffectType
import app.maket.model.Effect
import app.maket.model.normalizedPath
import app.maket.model.NodeType
import app.maket.model.PresetGroup
import app.maket.model.Shadow
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.ZOrder
import app.maket.model.ancestors
import app.maket.model.displayName
import app.maket.model.title
import app.maket.platform.exportFile
import app.maket.platform.ioDispatcher
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.ColorSwatch
import app.maket.ui.components.ConnectedActions
import app.maket.ui.components.GroupLabel
import app.maket.ui.components.propAlone
import app.maket.ui.components.propStart
import app.maket.model.FillType
import app.maket.model.GradientStop
import app.maket.model.ImageScale
import androidx.compose.ui.input.pointer.pointerInput
import app.maket.ui.components.NumberField
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.TipToggleButton
import app.maket.ui.icons.MaketIcons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import app.maket.ui.pressScale
import app.maket.ui.tr
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ======================================================================= sections

enum class Section { CODE, COMPONENT, TEXT, IMAGE, VECTOR, SHAPE, FILL, COLORS, STROKE, DISTORT, LAYOUT, CORNERS, OPACITY, EFFECTS, AUTO_LAYOUT, ARRANGE, PROTOTYPE, EXPORT }

fun sectionsFor(sel: List<Node>, inMain: Boolean = false): List<Section> {
    val n = sel.firstOrNull() ?: return emptyList()
    val out = mutableListOf<Section>()
    // Most used first, rarely used last
    if (n.isComponent || n.isComponentSet || n.mainId != null || sel.count { it.isComponent } >= 2 || (inMain && sel.size == 1) ||
        (n.libKey != null && (componentFor(n.libKey) != null || AllLibrary.any { it.key == n.libKey }))) out += Section.COMPONENT
    if (n.type == NodeType.TEXT) out += Section.TEXT
    if (n.type == NodeType.IMAGE) out += Section.IMAGE
    if (n.type != NodeType.GROUP && n.type != NodeType.IMAGE) out += Section.FILL
    // Groups too: their stroke traces what's inside (an imported icon), like a PNG's
    out += Section.STROKE
    out += Section.LAYOUT
    out += Section.ARRANGE
    val roundable = n.type == NodeType.RECT || n.type == NodeType.FRAME || n.type == NodeType.IMAGE ||
        n.type == NodeType.POLYGON || n.type == NodeType.STAR || n.type == NodeType.PATH
    if (roundable) out += Section.CORNERS
    out += Section.EFFECTS
    out += Section.OPACITY
    out += Section.AUTO_LAYOUT
    if (n.type == NodeType.POLYGON || n.type == NodeType.STAR || n.type == NodeType.ELLIPSE) out += Section.SHAPE
    // Figma's "Selection colors": every colour inside a group, frame, component or multi-selection
    if (sel.size > 1 || n.isContainer) out += Section.COLORS
    if ((n.type == NodeType.PATH || n.type == NodeType.LINE) && n.libKey == null) out += Section.VECTOR
    // Skew & perspective (the Figma "Skew" plugin, built in)
    // 3D works on anything (photos and components too); skew and points need shapes
    out += Section.DISTORT
    out += Section.EXPORT
    return out
}

fun Section.title(n: Node?): String = when (this) {
    Section.COMPONENT -> when {
        n == null -> tr("Component", "Компонент")
        n.isComponentSet -> tr("Component set", "Набор вариантов")
        n.isComponent -> tr("Main component", "Главный компонент")
        n.mainId != null -> tr("Instance", "Экземпляр")
        n.libKey == null -> tr("Component property", "Свойство компонента")
        else -> tr("Component", "Компонент")
    }
    Section.TEXT -> tr("Text", "Текст")
    Section.IMAGE -> tr("Image", "Изображение")
    Section.VECTOR -> tr("Points", "Точки")
    Section.SHAPE -> if (n?.type == NodeType.ELLIPSE) tr("Arc", "Дуга") else tr("Shape", "Форма")
    Section.FILL -> if (n?.type == NodeType.TEXT) tr("Color", "Цвет") else tr("Fill", "Заливка")
    Section.COLORS -> tr("Selection colors", "Цвета выделения")
    Section.CODE -> tr("Code", "Код")
    Section.DISTORT -> tr("3D & skew", "3D и наклон")
    Section.STROKE -> tr("Stroke", "Обводка")
    Section.LAYOUT -> tr("Position", "Позиция")
    Section.CORNERS -> tr("Corners", "Углы")
    Section.OPACITY -> tr("Layer", "Слой")
    Section.EFFECTS -> tr("Effects", "Эффекты")
    Section.AUTO_LAYOUT -> tr("Auto layout", "Автолэйаут")
    Section.ARRANGE -> tr("Arrange", "Порядок")
    Section.EXPORT -> tr("Export", "Экспорт")
    Section.PROTOTYPE -> tr("Prototype", "Прототип")
}

fun Section.icon(): ImageVector = when (this) {
    Section.COMPONENT -> MaketIcons.Components
    Section.TEXT -> MaketIcons.Text
    Section.IMAGE -> MaketIcons.Image
    Section.VECTOR -> MaketIcons.Vector
    Section.SHAPE -> MaketIcons.Star
    Section.FILL -> MaketIcons.Fill
    Section.COLORS -> MaketIcons.Fill
    Section.CODE -> Icons.Outlined.Code
    Section.DISTORT -> Icons.Outlined.Transform
    Section.STROKE -> MaketIcons.Stroke
    Section.LAYOUT -> MaketIcons.Size
    Section.CORNERS -> MaketIcons.Corner
    Section.OPACITY -> MaketIcons.Opacity
    Section.EFFECTS -> MaketIcons.Effects
    Section.AUTO_LAYOUT -> MaketIcons.AutoLayout
    Section.ARRANGE -> MaketIcons.Arrange
    Section.EXPORT -> MaketIcons.Export
    Section.PROTOTYPE -> Icons.Outlined.TouchApp
}

sealed interface ColorTarget {
    data class FillAt(val index: Int) : ColorTarget
    data class StrokeAt(val index: Int) : ColorTarget
    data class StopAt(val fill: Int, val stop: Int) : ColorTarget
    data class StrokeStopAt(val stroke: Int, val stop: Int) : ColorTarget
    data class EffectColor(val index: Int) : ColorTarget
    data class EffectColor2(val index: Int) : ColorTarget
    data object PageBackground : ColorTarget
    /** The file's own seed colour for its Material scheme. */
    data object SchemeSeed : ColorTarget
    /** Swaps one colour everywhere in the selection; [from] follows the edits. */
    class Replace(var from: Long) : ColorTarget
}

// ======================================================================= phone dock

/**
 * Figma-mobile style property dock: header with the selection, a row of property tabs,
 * and the editor of the chosen property right below — no hidden menus.
 */
@Composable
fun PropertyDock(state: EditorState, modifier: Modifier = Modifier) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    // While the dock slides away after the selection is cleared, it keeps showing what it showed
    val sel = app.maket.ui.components.lingering(state.selectedNodes.takeIf { it.isNotEmpty() }) ?: return
    val n = sel.firstOrNull() ?: return
    val sections = (if (state.devMode) listOf(Section.CODE) else emptyList()) + sectionsFor(sel, sel.size == 1 && state.mainAround(sel[0].id) != null)
    var colorTarget by remember { mutableStateOf<ColorTarget?>(null) }
    val active = state.dockSection?.takeIf { it in sections } ?: sections.first()
    val colors = MaterialTheme.colorScheme
    val pull = remember { DockPull() }
    val dragScope = rememberCoroutineScope()
    pull.dismissBy = with(density) { 72.dp.toPx() }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    pull.full = state.canvasSize.height - with(density) { (top + 8.dp).toPx() }
    // (never taller than the place there is: with the keyboard up its header stays on the screen)
    // (the last rows go under the system's bar, as lists do, rather than being cut off above it; not so over the keyboard)
    val under = if (WindowInsets.ime.getBottom(density) > 0) 0 else WindowInsets.navigationBars.getBottom(density)
    val cap = with(density) { minOf(320.dp.toPx() + under, pull.full - pull.chrome).coerceAtLeast(120.dp.toPx()) }
    pull.cap = cap
    // The handle pulls it both ways, up to the whole screen; the header only takes it down (or back from full)
    @Composable
    fun dragBy(up: Boolean): Modifier {
        val drag = rememberDraggableState { d -> pull.by(d, up) }
        return Modifier.draggable(drag, Orientation.Vertical, onDragStarted = { pull.hold() }, onDragStopped = { v ->
            dragScope.launch { if (pull.settle(v)) { Haptics.play(Haptic.CLICK); state.dockOpen = false } }
        })
    }

    // Keep the selected layer in view above the dock, so on-canvas handles (gradients, corners) stay reachable
    val dockH = state.dockHeight
    LaunchedEffect(state.selection, dockH > 0f, state.dockSection) {
        if (dockH > 0f) {
            kotlinx.coroutines.delay(120)
            state.ensureSelectionVisible(bottom = state.dockHeight + 32f * state.density)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { state.dockHeight = 0f } }
    // "Back" closes it, unless something newer is in hand (see the editor's own "back")
    val back = app.maket.ui.components.rememberBackPull(state.backIsDocks) { Haptics.play(Haptic.CLICK); state.dockOpen = false }
    val expressiveUi = app.maket.ui.theme.isExpressive
    Surface(
        modifier = modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .then(if (pull.tall) Modifier.height(with(density) { pull.height.toDp() }) else Modifier)
            // (what the canvas keeps clear of is the dock as it opens, not the whole screen it can be pulled to)
            .onSizeChanged { pull.now = it.height.toFloat(); if (!pull.tall) state.dockHeight = it.height.toFloat() }
            .coversBottom()
            .graphicsLayer { translationY = pull.down }
            .backSheet(back),
        // M3 standard bottom sheet: edge to edge, 28 dp top corners, level-1 elevation. The ground is that of every sheet:
        // Expressive has cards of fields on it, Material 3 the fields themselves
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = app.maket.ui.theme.sheetColor(),
        shadowElevation = 3.dp,
    ) { app.maket.ui.theme.SheetTheme { DockTheme {
        Column {
            Column(Modifier.onSizeChanged { pull.chrome = it.height.toFloat() }) {
            // Drag handle: up to the whole screen, down (or a tap) to hide
            app.maket.ui.components.SheetHandle(dragBy(true)) { state.dockOpen = false }
            // Header
            Row(Modifier.fillMaxWidth().then(dragBy(false)).padding(start = 16.dp, end = if (expressiveUi) 16.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                // The layer's mark: in a cookie as in the menus (Expressive), in a tonal circle as in Material's lists
                val mark = if (sel.size > 1) MaketIcons.Group else n.icon()
                if (expressiveUi) app.maket.ui.components.ShapeAvatar(app.maket.ui.components.UiShapes.Cookie9, colors.primaryContainer, false, size = 46.dp) {
                    Icon(mark, null, Modifier.size(22.dp), tint = colors.onPrimaryContainer)
                } else Box(Modifier.size(40.dp).clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(mark, null, Modifier.size(22.dp), tint = colors.onSecondaryContainer)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.clip(MaterialTheme.shapes.small).clickable(enabled = sel.size == 1) { state.renamingId = n.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The title cross-fades when the selection changes instead of snapping
                        AnimatedContent(
                            targetState = if (sel.size == 1) n.name else tr("${sel.size} layers", "Слоёв: ${sel.size}"),
                            transitionSpec = { fadeIn(Motion.effects()).togetherWith(fadeOut(Motion.effects())).using(SizeTransform(clip = false) { _, _ -> Motion.intSizeSmooth }) },
                            label = "dockTitle",
                            modifier = Modifier.weight(1f, fill = false),
                        ) { title ->
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (sel.size == 1) Icon(Icons.Outlined.Edit, tr("Rename", "Переименовать"), Modifier.padding(start = 6.dp).size(16.dp), tint = colors.onSurfaceVariant)
                    }
                    val b = state.selectionBounds
                    // Kind, then the size whose digits roll as it changes; the size moves to a second line on a narrow phone
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow {
                        Text(
                            (if (sel.size == 1) n.type.displayName() else tr("Mixed", "Разные")) + (if (b != null) " · " else ""),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                        if (b != null) app.maket.ui.components.AnimatedCount(
                            "${fmt(if (sel.size == 1) n.w else b.width)} × ${fmt(if (sel.size == 1) n.h else b.height)}",
                            MaterialTheme.typography.bodySmall, colors.onSurfaceVariant,
                        )
                    }
                }
                if (expressiveUi) {
                    // Actions as one connected group of tonal squircles, the close button set apart
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        DockAction(Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp, topEnd = 6.dp, bottomEnd = 6.dp)) { state.duplicate() }
                        DockAction(Icons.Outlined.Delete, tr("Delete", "Удалить"), RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp)) { state.deleteSelection() }
                    }
                    Spacer(Modifier.width(8.dp))
                    DockAction(Icons.Outlined.KeyboardArrowDown, tr("Hide properties", "Скрыть свойства"), CircleShape) { state.dockOpen = false }
                } else {
                    // Material 3: standard icon buttons
                    app.maket.ui.components.TipIconButton(Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), { state.duplicate() })
                    app.maket.ui.components.TipIconButton(Icons.Outlined.Delete, tr("Delete", "Удалить"), { state.deleteSelection() })
                    app.maket.ui.components.TipIconButton(Icons.Outlined.KeyboardArrowDown, tr("Hide properties", "Скрыть свойства"), { state.dockOpen = false })
                }
            }
            Spacer(Modifier.height(if (expressiveUi) 10.dp else 4.dp))
            VariationLookRow(state, Modifier.padding(bottom = 4.dp))
            fun pick(sec: Section) { state.dockSection = sec; if (sec != Section.FILL && sec != Section.CODE) state.propsSection = sec }
            val tabs = rememberLazyListState()
            val tabsBefore by androidx.compose.animation.core.animateFloatAsState(if (tabs.canScrollBackward) 1f else 0f, Motion.effects(), label = "tb")
            val tabsAfter by androidx.compose.animation.core.animateFloatAsState(if (tabs.canScrollForward) 1f else 0f, Motion.effects(), label = "ta")
            if (expressiveUi) KeepInView(tabs, sections.indexOf(active), sections.size)
            // Property tabs. Material 3: secondary scrollable tabs, each an icon beside its label, an underline under
            // the open one
            if (!expressiveUi) {
                val tabScroll = rememberScrollState()
                val before by androidx.compose.animation.core.animateFloatAsState(if (tabScroll.canScrollBackward) 1f else 0f, Motion.effects(), label = "tb")
                val after by androidx.compose.animation.core.animateFloatAsState(if (tabScroll.canScrollForward) 1f else 0f, Motion.effects(), label = "ta")
                androidx.compose.material3.SecondaryScrollableTabRow(
                    selectedTabIndex = sections.indexOf(active).coerceAtLeast(0),
                    // (a name at the edge melts away instead of being cut)
                    modifier = Modifier.fadingEdges(before, after, 40.dp),
                    scrollState = tabScroll,
                    containerColor = Color.Transparent,
                    edgePadding = 4.dp,
                    divider = {},
                ) {
                    sections.forEach { sec ->
                        androidx.compose.material3.LeadingIconTab(
                            selected = sec == active,
                            onClick = { Haptics.play(Haptic.TICK); pick(sec) },
                            icon = { Icon(sec.icon(), null, Modifier.size(20.dp)) },
                            text = { Text(sec.title(n), maxLines = 1, softWrap = false) },
                            selectedContentColor = colors.onSurface, unselectedContentColor = colors.onSurfaceVariant,
                        )
                    }
                }
                androidx.compose.material3.HorizontalDivider(color = colors.outlineVariant)
            } else LazyRow(
                state = tabs,
                modifier = Modifier.fadingEdges(tabsBefore, tabsAfter, 24.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sections, key = { it.name }) { sec ->
                    PropertyTab(
                        section = sec,
                        node = n,
                        selected = sec == active,
                        onClick = { Haptics.play(Haptic.TICK); pick(sec) },
                    )
                }
            }
            if (expressiveUi) Spacer(Modifier.height(10.dp))
            }
            run {
                AnimatedContent(
                    targetState = active,
                    modifier = if (pull.tall) Modifier.weight(1f) else Modifier,
                    transitionSpec = {
                        // M3 shared axis X (the transition for tabs): the old page slides 30 dp away and fades out in
                        // the first 90 ms, the new one slides in from 30 dp the other side and fades in after it;
                        // 300 ms on the emphasized curves, the sheet's height following on the same curve
                        val dir = if (sections.indexOf(targetState) >= sections.indexOf(initialState)) 1 else -1
                        val d30 = with(density) { 30.dp.roundToPx() }
                        val inE = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
                        val outE = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
                        (slideInHorizontally(androidx.compose.animation.core.tween(300, easing = inE)) { d30 * dir } + fadeIn(androidx.compose.animation.core.tween(210, delayMillis = 90, easing = androidx.compose.animation.core.LinearOutSlowInEasing)))
                            .togetherWith(slideOutHorizontally(androidx.compose.animation.core.tween(300, easing = outE)) { -d30 * dir } + fadeOut(androidx.compose.animation.core.tween(90, easing = androidx.compose.animation.core.FastOutLinearInEasing)))
                            .using(SizeTransform(clip = true) { _, _ -> androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)) })
                    },
                    label = "dock",
                ) { sec ->
                    val scroll = rememberScrollState()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            // Rows that appear or vanish inside a section (dash fields, gradient stops…) glide the panel's height
                            .then(if (pull.tall) Modifier.fillMaxHeight() else Modifier.animateContentSize(Motion.intSizeSmooth).heightIn(max = with(density) { cap.toDp() }))
                            .sheetWindow(scroll, side = if (expressiveUi) 12.dp else 16.dp)
                            .verticalScroll(scroll)
                            .navigationBarsPadding(),
                    ) {
                        // Expressive: groups of fields on segmented cards; Material 3: on the sheet, parted by dividers
                        Box(Modifier.onSizeChanged { if (sec == active) pull.content = it.height.toFloat() + under }.padding(top = if (expressiveUi) 0.dp else 16.dp, bottom = 16.dp)) {
                            app.maket.ui.components.PropColumn(cards = expressiveUi) { SectionBody(sec, state, compact = true) { colorTarget = it } }
                        }
                    }
                }
            }
        }
    } } }
    ColorPickerFor(state, colorTarget, compact = true) { colorTarget = null }
}

/** Buttons that lie on the dock itself: as light as its cards. */
@Composable
private fun dockButtonColor(): Color = MaterialTheme.colorScheme.let { if (it.surface.luminance() < 0.5f) it.surfaceContainerHighest else it.surfaceContainerLowest }

/** In the dock fields and unchosen buttons are a tone softer than elsewhere: many of them stand side by side. */
@Composable
private fun DockTheme(content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val soft = remember(c) { if (c.surface.luminance() < 0.5f) c else c.copy(surfaceContainerHighest = c.surfaceContainerHigh) }
    MaterialTheme(colorScheme = soft, content = content)
}

/** How far the dock is pulled: down to close it, up (by its handle) over the whole screen. */
private class DockPull {
    /** Pulled down by this much, px. */
    var down by mutableStateOf(0f)
    /** Its height while it is pulled up; 0: as tall as what is in it, no taller than [cap]. */
    private var up by mutableStateOf(0f)
    /** Measured: the header with the tabs, what the open section takes, the dock as it is. */
    var chrome by mutableStateOf(0f)
    var content = 0f; var now = 0f
    var full by mutableStateOf(0f)
    var cap = 0f; var dismissBy = 0f
    val tall get() = up > 0f
    val height get() = up.coerceAtMost(full)
    private val rest get() = chrome + minOf(content, cap)
    private var going: kotlinx.coroutines.Job? = null

    fun hold() { going?.cancel(); going = null }

    fun by(d: Float, mayRise: Boolean) {
        if (down > 0f || !tall && d > 0f) { down = (down + d).coerceAtLeast(0f); return }
        if (!tall && !mayRise) return
        val h = (if (tall) height else now) - d
        // Back at its own size it goes on as a pull down
        if (h <= rest) { up = 0f; down = 0f } else up = h.coerceAtMost(full)
    }

    /** Lets it come to rest; true: it is to be closed. */
    suspend fun settle(v: Float): Boolean = kotlinx.coroutines.coroutineScope {
        going = coroutineContext[kotlinx.coroutines.Job]
        if (down > 0f) {
            if (down > dismissBy || v > 900f) return@coroutineScope true
            androidx.compose.animation.core.animate(down, 0f, animationSpec = Motion.smooth()) { x, _ -> down = x }
        } else if (tall) {
            val open = v < -600f || v < 600f && height > (rest + full) / 2f
            if (open) Haptics.play(Haptic.TICK)
            androidx.compose.animation.core.animate(height, if (open) full else rest, -v, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 420f)) { x, _ -> up = x.coerceAtLeast(1f) }
            if (!open) up = 0f
        }
        false
    }
}

/**
 * The open tab is always whole on the screen: the row follows it while it widens to show its name, clear of the soft edges.
 * It is brought in once, when it is opened; after that the row is the finger's.
 */
@Composable
private fun KeepInView(row: androidx.compose.foundation.lazy.LazyListState, index: Int, count: Int) {
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    LaunchedEffect(row, index, count) {
        if (index < 0) return@LaunchedEffect
        fun seen() = row.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        // (the row knows its tabs only after it is laid out)
        var wait = 0
        while (row.layoutInfo.totalItemsCount != count && wait++ < 30) androidx.compose.runtime.withFrameNanos { }
        if (seen() == null) row.scrollToItem(index)
        val start = androidx.compose.runtime.withFrameNanos { it }
        var now = start
        while (now - start < 600_000_000L) {
            if (row.isScrollInProgress) return@LaunchedEffect
            seen()?.let { t ->
                val i = row.layoutInfo
                val right = t.offset + t.size - (i.viewportEndOffset - i.afterContentPadding.coerceAtLeast(if (index < count - 1) edge.toInt() else 0))
                val left = t.offset - (if (index > 0) edge.toInt() else 0)
                val by = if (right > 0) minOf(right, left.coerceAtLeast(0)) else if (left < 0) left else 0
                // Glides there rather than jumping
                if (by != 0) row.dispatchRawDelta(if (kotlin.math.abs(by) < 3) by.toFloat() else by * 0.3f)
            }
            now = androidx.compose.runtime.withFrameNanos { it }
        }
    }
}

@Composable
private fun PropertyTab(section: Section, node: Node, selected: Boolean, onClick: () -> Unit) {
    // M3 Expressive standard button group (small, 40 dp): unselected buttons are round icon buttons on surface
    // container high; the selected one fills with primary, shows its label and squares its corners (round → 12 dp);
    // a pressed button squares off too. Shape and width move on the fast spatial spring, colour on fast effects.
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val r by animateDpAsState(if (selected || pressed) 12.dp else 20.dp, Motion.fastSpatial(), label = "tabR")
    val bg by animateColorAsState(if (selected) colors.primary else dockButtonColor(), Motion.fastEffects(), label = "tabBg")
    val fg by animateColorAsState(if (selected) colors.onPrimary else colors.onSurfaceVariant, Motion.fastEffects(), label = "tabFg")
    Row(
        Modifier
            .pressScale(interaction, 0.94f)
            .height(40.dp)
            .clip(RoundedCornerShape(r))
            .background(bg)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .animateContentSize(Motion.intSizeSpatial)
            .semantics { contentDescription = section.title(node) }
            .padding(horizontal = if (selected) 16.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(section.icon(), null, Modifier.size(24.dp), tint = fg)
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Text(section.title(node), style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
        }
    }
}

@Composable
fun ColorDot(color: Color, size: Dp, modifier: Modifier = Modifier) {
    val outline = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    Canvas(modifier.size(size).clip(CircleShape)) {
        if (color.alpha < 1f) {
            val c = this.size.width / 4f
            for (i in 0 until 4) for (j in 0 until 4) {
                drawRect(if ((i + j) % 2 == 0) Color.White else Color(0xFFD9D9D9), androidx.compose.ui.geometry.Offset(i * c, j * c), androidx.compose.ui.geometry.Size(c, c))
            }
        }
        drawCircle(color)
        drawCircle(outline, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }
}

// ======================================================================= desktop panel

@Composable
fun DesignPanel(state: EditorState, compact: Boolean, modifier: Modifier = Modifier) {
    var colorTarget by remember { mutableStateOf<ColorTarget?>(null) }
    val sel = state.selectedNodes
    val n = sel.firstOrNull()
    Column(modifier) {
    // Design | Prototype (Figma's tabs)
    ModeTabs(state)
    if (state.prototypeMode) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 24.dp)) {
            PrototypePanel(state, compact = false)
        }
    } else if (state.motion.on && state.motion.side) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 24.dp)) { MotionSide(state) }
    } else {
    val scrolled = rememberScrollState()
    val panelHeight = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // Where each section begins, counted from the top of the whole list
    val places = remember { HashMap<Section, Int>() }
    val listTop = remember { floatArrayOf(0f) }
    Column(Modifier.weight(1f).onSizeChanged { panelHeight.intValue = it.height }.verticalScroll(scrolled).onGloballyPositioned { listTop[0] = it.positionInRoot().y }.padding(bottom = 24.dp)) {
        if (n == null) {
            PageSection(state) { colorTarget = it }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.clip(MaterialTheme.shapes.small).clickable(enabled = sel.size == 1) { state.renamingId = n.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (sel.size == 1) n.name else tr("${sel.size} layers", "Слоёв: ${sel.size}"), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (sel.size == 1) Icon(Icons.Outlined.Edit, tr("Rename", "Переименовать"), Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(if (sel.size == 1) n.type.displayName() else tr("Mixed", "Разные"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val hidden = sel.all { !it.visible }
                TipIconButton(if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (hidden) tr("Show", "Показать") else tr("Hide", "Скрыть"), { state.toggleVisible() })
                val locked = sel.all { it.locked }
                TipIconButton(if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, if (locked) tr("Unlock", "Разблокировать") else tr("Lock", "Заблокировать"), { state.toggleLocked() })
            }
            VariationLookRow(state)
            // Sections in labelled groups (Content · Layout · Appearance · Export & more), each group a segmented
            // card; a header click folds a section away. Rare sections start folded.
            val secs = (if (state.devMode) listOf(Section.CODE) else emptyList()) + sectionsFor(sel, sel.size == 1 && state.mainAround(sel[0].id) != null)
            val groups = listOf(
                tr("Content", "Содержимое") to listOf(Section.CODE, Section.COMPONENT, Section.TEXT, Section.IMAGE, Section.SHAPE, Section.VECTOR),
                tr("Layout", "Расположение") to listOf(Section.LAYOUT, Section.AUTO_LAYOUT, Section.ARRANGE),
                tr("Appearance", "Внешний вид") to listOf(Section.FILL, Section.STROKE, Section.CORNERS, Section.EFFECTS, Section.OPACITY, Section.COLORS),
                tr("Prototype", "Прототип") to listOf(Section.PROTOTYPE),
                tr("Export & more", "Экспорт и другое") to listOf(Section.EXPORT, Section.DISTORT),
            )
            // What is in sight of the panel comes at once, the sections below it a frame later each: picking a layer doesn't stop for them
            val shown = groups.flatMap { (_, members) -> secs.filter { it in members }.sortedBy { members.indexOf(it) } }
            val room = panelHeight.intValue
            val ready = remember { androidx.compose.runtime.mutableStateOf<Set<Section>>(emptySet()) }
            val atOnce = remember(shown) {
                var left = if (scrolled.value > 0) Int.MAX_VALUE else if (room > 0) room else 1200
                shown.takeWhile { sec -> (left > 0).also { left -= if (sec in state.foldedSections) 60 else sectionHeights[sec] ?: 260 } }.toSet()
            }
            LaunchedEffect(shown) {
                val there = ready.value.filterTo(HashSet()) { it in shown }
                for (sec in shown) if (sec !in atOnce && sec !in there) { androidx.compose.runtime.withFrameNanos { }; there += sec; ready.value = there.toSet() }
                ready.value = shown.toSet()
            }
            // "Export…" and the like, chosen from a menu or by keys: the section opens and comes into view
            LaunchedEffect(state.sectionAsk) {
                val (sec, _) = state.sectionAsk ?: return@LaunchedEffect
                if (sec !in shown) return@LaunchedEffect
                state.foldedSections -= sec
                repeat(40) { if (ready.value.containsAll(shown) && it > 2) return@repeat; androidx.compose.runtime.withFrameNanos { } }
                places[sec]?.let { scrolled.animateScrollTo((it - 8).coerceIn(0, scrolled.maxValue), Motion.smooth()) }
                // (opened only now it has grown, and there is more to scroll than there was)
                var most = -1; var k = 0
                while (k++ < 40 && most != scrolled.maxValue) { most = scrolled.maxValue; repeat(4) { androidx.compose.runtime.withFrameNanos { } } }
                places[sec]?.let { val to = (it - 8).coerceIn(0, scrolled.maxValue); if (kotlin.math.abs(to - scrolled.value) > 4) scrolled.animateScrollTo(to, Motion.smooth()) }
                state.sectionAsk = null
            }
            groups.forEach { (label, members) ->
                val list = secs.filter { it in members }.sortedBy { members.indexOf(it) }
                if (list.isEmpty()) return@forEach
                Text(
                    label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 8.dp),
                )
                val e = app.maket.ui.theme.isExpressive
                // Expressive: each group is a segmented card. Material 3: flat sections on the panel, split by dividers
                Column(Modifier.padding(horizontal = if (e) 8.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(if (e) 2.dp else 0.dp)) {
                    list.forEachIndexed { i, sec ->
                        if (!e && i > 0) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        val outer = 20.dp
                        val inner = 6.dp
                        val shape = RoundedCornerShape(
                            topStart = if (i == 0) outer else inner, topEnd = if (i == 0) outer else inner,
                            bottomStart = if (i == list.lastIndex) outer else inner, bottomEnd = if (i == list.lastIndex) outer else inner,
                        )
                        val open = sec !in state.foldedSections
                        Column(Modifier.fillMaxWidth().then(if (e) Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainer) else Modifier).onGloballyPositioned { places[sec] = (it.positionInRoot().y - listTop[0]).toInt() }.animateContentSize(Motion.intSizeSmooth)) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { state.foldedSections = if (open) state.foldedSections + sec else state.foldedSections - sec }
                                    .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (e) Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Icon(sec.icon(), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                } else Icon(sec.icon(), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(10.dp))
                                Text(sec.title(n), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                val rot by androidx.compose.animation.core.animateFloatAsState(if (open) 0f else -90f, label = "fold")
                                Icon(Icons.Outlined.KeyboardArrowDown, if (open) tr("Fold", "Свернуть") else tr("Unfold", "Развернуть"), Modifier.size(20.dp).graphicsLayer { rotationZ = rot }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (open) {
                                // Already inside a section of the panel: its groups are parted by dividers in both designs
                                if (sec in atOnce || sec in ready.value) app.maket.ui.components.PropColumn(cards = false, modifier = Modifier.onSizeChanged { sectionHeights[sec] = it.height }.padding(bottom = 14.dp)) {
                                    SectionBody(sec, state, compact = compact) { colorTarget = it }
                                } else Spacer(Modifier.fillMaxWidth().height(with(androidx.compose.ui.platform.LocalDensity.current) { (sectionHeights[sec] ?: 260).toDp() }))
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
    ColorPickerFor(state, colorTarget, compact) { colorTarget = null }
}

/** How tall each section was last: its place is kept until it is there. */
private val sectionHeights = HashMap<Section, Int>()

// ======================================================================= shared section bodies

private val H = 16.dp

/** Fields that belong together: a group of its own in the panel (see [app.maket.ui.components.PropColumn]). */
@Composable
private fun PropGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().propAlone(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (title != null) GroupLabel(title)
        content()
    }
}

@Composable
private fun Hint(text: String) {
    if (!app.maket.ui.Tips.enabled) return
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
}

@Composable
private fun FieldRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = H),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { app.maket.ui.components.toggleHaptic(!checked); onChange(!checked) }.padding(horizontal = H, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        app.maket.ui.components.AppSwitch(checked = checked, onCheckedChange = { onChange(it) })
    }
}

@Composable
private fun ChipRow(options: List<Pair<Float, String>>, value: Float, onPick: (Float) -> Unit) {
    Row(
        Modifier.fillMaxWidth().slidingRow().padding(horizontal = H),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (v, label) ->
            app.maket.ui.components.TonalChip(selected = kotlin.math.abs(value - v) < 0.5f, onClick = { Haptics.play(Haptic.TICK); onPick(v) }, label = { Text(label) })
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    suffix: String = "",
    fieldRange: ClosedFloatingPointRange<Float> = range,
    onChange: (Float) -> Unit,
) {
    val per = (range.endInclusive - range.start) / 240f
    Column(Modifier.fillMaxWidth().padding(horizontal = H).mouseScrub(value, range, per) { onChange(it.roundToInt().toFloat()) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).mouseScrub(value, range, per, left = true) { onChange(it.roundToInt().toFloat()) })
            NumberField("", value, onChange, Modifier.width(96.dp), min = fieldRange.start, max = fieldRange.endInclusive, suffix = suffix)
        }
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = { if (app.maket.ui.components.Typing.on) focus.clearFocus(); onChange(it.roundToInt().toFloat()) }, valueRange = range)
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T?, wrap: Boolean = false, onPick: (T) -> Unit) {
    if (wrap) {
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, label) -> app.maket.ui.components.TonalChip(selected = v == selected, onClick = { Haptics.play(Haptic.TICK); onPick(v) }, label = { Text(label) }) }
        }
        return
    }
    val ls = rememberLazyListState()
    LazyRow(Modifier.meltingRow(ls), ls, PaddingValues(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { (v, label) ->
            app.maket.ui.components.TonalChip(
                selected = v == selected,
                onClick = { Haptics.play(Haptic.TICK); onPick(v) },
                label = { Text(label) },
                
            )
        }
    }
}

@Composable
fun SectionBody(section: Section, state: EditorState, compact: Boolean, onPickColor: (ColorTarget) -> Unit) {
    val sel = state.selectedNodes
    val n = sel.firstOrNull() ?: return
    when (section) {
        Section.CODE -> DevCodeBody(state, n)
        Section.COMPONENT -> {
            // How it looks comes first: light or dark and its palette
            val library = n.libKey != null && !n.isComponent && n.mainId == null
            if (library && !ownKit(n.libKey)) AppearanceBody(state, n)
            ComponentBody(state, n)
            if (library) {
                MotionBody(state, n)
            }
        }
        Section.TEXT -> TextBody(state, n)
        Section.IMAGE -> { if (n.video != null) VideoBody(state, n); ImageBody(state, n); RecolourBlock(state, n, onPickColor); ChromaKeyBlock(state, n) }
        Section.VECTOR -> VectorBody(state, n)
        Section.SHAPE -> ShapeBody(state, n)
        Section.FILL -> FillBody(state, n, onPickColor)
        Section.COLORS -> SelectionColorsBody(state, onPickColor)
        Section.DISTORT -> DistortBody(state, sel)
        Section.STROKE -> StrokeBody(state, n, onPickColor)
        Section.LAYOUT -> LayoutBody(state, n, sel.size)
        Section.CORNERS -> CornersBody(state, n)
        Section.OPACITY -> {
            PropGroup {
            SliderRow(tr("Layer opacity", "Непрозрачность слоя"), (n.opacity * 100f).roundToInt().toFloat(), 0f..100f, "%") { v ->
                state.updateSelected("opacity") { it.copy(opacity = v / 100f) }
            }
            ChipRow(listOf(25, 50, 75, 100).map { it to "$it%" }, (n.opacity * 100).roundToInt()) { v ->
                state.updateSelected { it.copy(opacity = v / 100f) }
            }
            }
            PropGroup {
            BlendPicker(state, n)
            // Masks live here now: the layer clips everything above it in its group or frame
            SwitchRow(tr("Use as mask", "Использовать как маску"), n.isMask) { state.useAsMask() }
            }
            Row(Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = { state.stylesOpen = true }) {
                    Icon(Icons.Outlined.Palette, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Styles — save or apply a look", "Стили — сохранить или применить"))
                }
            }
            if (n.isMask) Hint(tr("Layers above it in the same group are shown only inside its shape.", "Слои выше в той же группе видны только внутри её формы."))
        }
        Section.EFFECTS -> EffectsBody(state, n, onPickColor)
        Section.AUTO_LAYOUT -> AutoLayoutBody(state, n, sel.size)
        Section.ARRANGE -> ArrangeBody(state, sel.size)
        Section.EXPORT -> ExportBody(state)
        Section.PROTOTYPE -> PrototypeBody(state, n)
    }
}

// ---------------------------------------------------------------- color

private fun withAlpha(c: Long, alphaPercent: Float): Long {
    val a = (alphaPercent / 100f * 255f).roundToInt().coerceIn(0, 255).toLong()
    return (c and 0x00FFFFFF) or (a shl 24)
}

private fun alphaPercent(c: Long): Float = (((c shr 24) and 0xFF) / 255f * 100f).roundToInt().toFloat()

@Composable
private fun documentColors(state: EditorState): List<Long> = remember(state.document.pages) {
    state.document.pages.flatMap { p -> p.nodes.flatMap { nn -> nn.fills.map { it.color } + nn.strokes.map { it.color } } }
        .map { it or 0xFF000000 }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(10)
}

/** One-tap color strip: custom picker, colors already used in the file, then the palette. */
@Composable
private fun SwatchStrip(state: EditorState, current: Long?, onPick: (Long) -> Unit, onCustom: () -> Unit) {
    val docColors = documentColors(state)
    val all = (docColors + PaletteColors).distinct()
    val cur = current?.let { it or 0xFF000000 }
    val ls = rememberLazyListState()
    LazyRow(Modifier.meltingRow(ls), ls, PaddingValues(horizontal = H), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        item {
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .pressScale(interaction)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Brush.sweepGradient(listOf(0f, 60f, 120f, 180f, 240f, 300f, 359f).map { Color.hsv(it, 0.55f, 1f) }))
                    .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onCustom),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, tr("Custom color", "Свой цвет"), Modifier.size(18.dp))
                }
            }
        }
        items(all) { c ->
            val selected = c == cur
            val interaction = remember { MutableInteractionSource() }
            val ring by animateFloatAsState(if (selected) 1f else 0f, Motion.fastSpatial(), label = "ring")
            Box(
                Modifier
                    .pressScale(interaction)
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = ring), CircleShape)
                    .clickable(interactionSource = interaction, indication = null) {
                        Haptics.play(Haptic.TICK)
                        onPick(c)
                    },
                contentAlignment = Alignment.Center,
            ) {
                ColorDot(c.toColor(), 40.dp - 10.dp * ring)
            }
        }
    }
}

/** Figma-style paint field: the swatch sits inside the field, tap it for the full picker, type a hex next to it. */
@Composable
private fun HexField(color: Long, onColor: (Long) -> Unit, onSwatch: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var text by remember(color) { mutableStateOf(color.toColor().toHex()) }
    var focused by remember { mutableStateOf(false) }
    // Same container as the number fields: a tonal box (Expressive) or an M3 filled field with its indicator line
    Box(modifier.height(44.dp).then(app.maket.ui.components.fieldContainer(focused)), contentAlignment = Alignment.CenterStart) {
        Row(Modifier.padding(start = 8.dp, end = 10.dp).onFocusChanged { focused = it.hasFocus }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onSwatch)) {
                ColorSwatch(color.toColor(), size = 28.dp)
            }
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = text,
                onValueChange = { t ->
                    text = t.removePrefix("#").take(6).uppercase()
                    parseHex(t, 1f)?.let { c -> onColor((c.toArgbLong() and 0x00FFFFFF) or (color and 0xFF000000)) }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {}),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PaintEditor(
    state: EditorState,
    color: Long,
    visible: Boolean,
    keyPrefix: String,
    onColor: (Long, String) -> Unit,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onCustom: () -> Unit,
    controls: Boolean = true,
    inline: Boolean = false,
    /** A gradient's stop: the row removes the stop (the eye and the bin of the whole paint are in its header). */
    stop: Boolean = false,
    canRemove: Boolean = true,
) {
    val picking = state.eyedropper != null
    if (inline) {
        // The top half of the colour place, right in the panel; the colours to take follow as their own group
        ColorTune(
            color.toColor(), { c -> onColor(c.toArgbLong(), "$keyPrefix-colour") },
            onEyedropper = {
                Haptics.play(Haptic.CLICK)
                state.eyedropperRaw = false
                state.eyedropper = if (picking) null else { c -> onColor((c and 0x00FFFFFF) or (color and 0xFF000000).let { if (it == 0L) 0xFF000000 else it }, "$keyPrefix-eyedropper") }
            },
            embedded = true, modifier = Modifier.padding(horizontal = H),
        )
        return
    }
    val ex = app.maket.ui.theme.isExpressive
    val eyedropper: @Composable () -> Unit = {
        // Eyedropper: pick any colour from the canvas
        IconButton(
            onClick = {
                Haptics.play(Haptic.CLICK)
                state.eyedropperRaw = false
                state.eyedropper = if (picking) null else { c -> onColor((c and 0x00FFFFFF) or (color and 0xFF000000).let { if (it == 0L) 0xFF000000 else it }, "$keyPrefix-eyedropper") }
            },
            // Expressive: a tonal squircle (round while picking); Material 3: a standard toggle icon button
            modifier = Modifier.size(40.dp)
                .clip(if (ex) RoundedCornerShape(if (picking) 20.dp else 12.dp) else CircleShape)
                .background(
                    if (picking) (if (ex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer)
                    else if (ex) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
                ),
        ) {
            Icon(
                Icons.Outlined.Colorize, tr("Eyedropper", "Пипетка"), Modifier.size(if (ex) 20.dp else 24.dp),
                tint = if (picking) (if (ex) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer)
                    else if (ex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val tail: @Composable () -> Unit = {
        if (controls) {
            if (!stop) IconButton(onClick = onToggle, modifier = Modifier.size(width = 44.dp, height = 48.dp)) {
                Icon(if (visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (visible) tr("Hide", "Скрыть") else tr("Show", "Показать"), Modifier.size(20.dp))
            }
            IconButton(onClick = onRemove, enabled = canRemove, modifier = Modifier.size(width = 44.dp, height = 48.dp)) {
                Icon(if (stop) Icons.Outlined.Remove else Icons.Outlined.Close, if (stop) tr("Remove the stop", "Убрать точку") else tr("Remove", "Убрать"), Modifier.size(20.dp))
            }
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        // A narrow panel (the desktop side panel) can't fit everything on one line without cutting the hex:
        // it takes two — colour and eyedropper, then opacity and the row's controls
        if (maxWidth < 360.dp) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = H, end = if (controls) 8.dp else H), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    HexField(color, { onColor(it, "$keyPrefix-hex") }, onCustom, Modifier.weight(1f))
                    eyedropper()
                }
                Row(Modifier.fillMaxWidth().padding(start = H, end = if (controls) 8.dp else H), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Opacity", "Прозрачность"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1)
                    NumberField("", alphaPercent(color), { a -> onColor(withAlpha(color, a), "$keyPrefix-alpha") }, Modifier.width(88.dp), min = 0f, max = 100f, suffix = "%")
                    tail()
                }
            }
        } else Row(
            Modifier.fillMaxWidth().padding(start = H, end = if (controls) 8.dp else H),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HexField(color, { onColor(it, "$keyPrefix-hex") }, onCustom, Modifier.weight(1f))
            eyedropper()
            NumberField("", alphaPercent(color), { a -> onColor(withAlpha(color, a), "$keyPrefix-alpha") }, Modifier.width(72.dp), min = 0f, max = 100f, suffix = "%")
            tail()
        }
    }
    val keepAlpha: (Long) -> Long = { c -> (c and 0x00FFFFFF) or (color and 0xFF000000).let { if (it == 0L) 0xFF000000 else it } }
    SwatchStrip(state, color, onPick = { c -> onColor(keepAlpha(c), "$keyPrefix-swatch") }, onCustom = onCustom)
}

/** Colours to take: the file's, ready-made sets and the user's own, then the variable this paint is tied to. */
@Composable
private fun PaletteGroup(state: EditorState, color: Long, varId: String?, onBind: (String?) -> Unit, onPick: (Long) -> Unit) {
    PropGroup(tr("Colours", "Цвета")) {
        ColorChoices(color, onPick, documentColors(state), Modifier.padding(horizontal = H), state, onVariable = { onBind(it) })
        VarBindRow(state, varId, color, onBind)
    }
}

/**
 * One paint in a stack (a fill, a stroke): what it is, then hide, move over the next one and remove. The paint whose
 * gradient is being placed on the canvas is outlined; a tap on the row picks it.
 */
@Composable
private fun PaintHeader(
    state: EditorState, i: Int, count: Int, title: String, paint: Fill, visible: Boolean,
    onToggle: () -> Unit, onUp: () -> Unit, onRemove: () -> Unit, onPhoto: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val gradient = paint.type != FillType.SOLID && paint.type != FillType.IMAGE
    val on = gradient && count > 1 && state.gradientTarget()?.index == i
    Row(
        Modifier.fillMaxWidth().propStart().padding(start = H - 8.dp, end = 8.dp).clip(RoundedCornerShape(12.dp))
            .clickable(enabled = gradient && count > 1) { Haptics.play(Haptic.TICK); state.gradientIndex = i }.height(40.dp).padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val stops = paint.stops.sortedBy { it.pos }
        val dot = if (gradient && stops.size >= 2) Brush.linearGradient(*stops.map { it.pos.coerceIn(0f, 1f) to it.color.toColor() }.toTypedArray())
            else androidx.compose.ui.graphics.SolidColor(paint.color.toColor())
        if (paint.type != FillType.IMAGE) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(dot).border(if (on) 2.dp else 1.dp, if (on) colors.primary else colors.outlineVariant, CircleShape))
            Spacer(Modifier.width(10.dp))
        }
        Text(title, style = MaterialTheme.typography.titleSmall, color = if (on) colors.primary else colors.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
        // A photo instead of a colour: with the other actions, so the row of paint kinds keeps the whole width
        if (onPhoto != null) app.maket.ui.components.Tip(tr("Fill with photo", "Заливка фото")) {
            IconButton(onClick = { Haptics.play(Haptic.CLICK); onPhoto() }, modifier = Modifier.size(48.dp)) { Icon(MaketIcons.Image, tr("Fill with photo", "Заливка фото"), Modifier.size(20.dp)) }
        }
        if (i < count - 1) IconButton(onClick = { Haptics.play(Haptic.TICK); onUp() }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.KeyboardArrowDown, tr("Swap with the next one", "Поменять со следующей"), Modifier.size(20.dp))
        }
        IconButton(onClick = onToggle, modifier = Modifier.size(48.dp)) {
            Icon(if (visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (visible) tr("Hide", "Скрыть") else tr("Show", "Показать"), Modifier.size(20.dp))
        }
        IconButton(onClick = { Haptics.play(Haptic.CLICK); onRemove() }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.Delete, tr("Remove", "Убрать"), Modifier.size(20.dp))
        }
    }
}

private fun <T> List<T>.swapped(i: Int, j: Int): List<T> = if (i !in indices || j !in indices) this else toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }

@Composable
private fun AddButton(label: String, onClick: () -> Unit) {
    Row(Modifier.padding(horizontal = H)) {
        FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); onClick() }) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    }
}

/** What a live copy (or a device's screen) shows: which screen, how it sits in the outline, the way to it and out of it. */
@Composable
private fun LiveBlock(state: EditorState, n: Node) {
    val colors = MaterialTheme.colorScheme
    val src = state.liveSourceOf(n)
    var picking by remember { mutableStateOf(false) }
    // The file's screens; one that has this very layer on it can't be shown here
    val inside = remember(n.id, state.nodeMap) { state.nodeMap.ancestors(n).map { it.id }.toSet() }
    val screens = state.document.pages.flatMap { p -> p.nodes.filter { it.parentId == null && (it.type == NodeType.FRAME || it.id == n.liveOf) && it.id !in inside && it.id != n.id }.map { p to it } }
    Column(Modifier.fillMaxWidth().padding(horizontal = H, vertical = 4.dp).clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHighest).padding(vertical = 8.dp)) {
        Box {
            Row(
                Modifier.fillMaxWidth().clickable { Haptics.play(Haptic.TICK); picking = true }.padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(MaketIcons.Frame, null, Modifier.size(24.dp), tint = colors.primary)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Shows live", "Показывает вживую"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Text(src?.name ?: if (n.liveOf.isNullOrEmpty()) tr("Choose a screen", "Выберите экран") else tr("The original is gone", "Оригинала больше нет"), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Icon(Icons.Outlined.KeyboardArrowDown, null, tint = colors.onSurfaceVariant)
            }
            app.maket.ui.components.DropdownMenu(picking, { picking = false }) {
                fun pick(id: String) { picking = false; Haptics.play(Haptic.CLICK); state.updateNode(n.id) { it.copy(liveOf = id) } }
                if (!n.liveOf.isNullOrEmpty()) DropdownMenuItem(text = { Text(tr("Nothing", "Ничего")) }, onClick = { pick("") })
                screens.forEach { (p, f) ->
                    DropdownMenuItem(
                        text = { Text(if (p.id == state.page.id) f.name else "${f.name} · ${p.name}", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        trailingIcon = if (f.id == n.liveOf) ({ Icon(Icons.Outlined.Check, null) }) else null, onClick = { pick(f.id) },
                    )
                }
                if (screens.isEmpty()) DropdownMenuItem(text = { Text(tr("No screens in the file yet", "В файле ещё нет экранов")) }, onClick = { picking = false }, enabled = false)
            }
        }
        if (src != null) {
            app.maket.ui.components.ConnectedToggle(
                listOf(tr("Fill", "Заполнить"), tr("Whole", "Целиком")), if (n.imageScale == app.maket.model.ImageScale.FIT) 1 else 0,
                { i -> Haptics.play(Haptic.TICK); state.updateNode(n.id) { it.copy(imageScale = if (i == 1) app.maket.model.ImageScale.FIT else app.maket.model.ImageScale.FILL) } },
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp), height = 40.dp,
            )
            Row(Modifier.padding(horizontal = 4.dp)) {
                TextButton(onClick = { Haptics.play(Haptic.CLICK); state.showLiveSource(n) }) { Text(tr("Go to it", "Перейти"), maxLines = 1) }
                TextButton(onClick = { Haptics.play(Haptic.CLICK); state.unrollLive() }) { Text(tr("Make ordinary layers", "Сделать слоями"), maxLines = 1) }
            }
        }
    }
}

@Composable
private fun FillBody(state: EditorState, n: Node, pick: (ColorTarget) -> Unit) {
    val isOpen = n.type == NodeType.LINE || (n.type == NodeType.PATH && !n.closed)
    if (isOpen) {
        Hint(tr("Lines and open paths have no fill. Use Stroke to color them.", "У линий и открытых контуров нет заливки — цвет задаётся в «Обводке»."))
        return
    }
    if (n.liveOf != null) LiveBlock(state, n)
    if (n.type == NodeType.PATH && n.isIconLike() && !n.name.isIconLayer()) Row(Modifier.padding(horizontal = H, vertical = 2.dp)) {
        androidx.compose.material3.FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); state.swapIcon(n.id) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp), modifier = Modifier.height(36.dp)) {
            Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr("Replace icon", "Заменить иконку"), style = MaterialTheme.typography.labelLarge)
        }
    }
    if (n.fills.isEmpty()) {
        Hint(tr("This layer has no fill.", "У этого слоя нет заливки."))
        AddButton(tr("Add fill", "Добавить заливку")) {
            state.updateSelected { it.copy(fills = listOf(Fill(if (it.type == NodeType.TEXT) 0xFF1D1B20 else 0xFFD9D9D9))) }
        }
        return
    }
    n.fills.forEachIndexed { i, f ->
        fun updFill(key: String?, g: (Fill) -> Fill) {
            // The gradient being changed is the one with handles on the canvas
            state.gradientIndex = i
            val upd: (Node) -> Node = { nn -> nn.copy(fills = nn.fills.mapIndexed { j, ff -> if (j == i) g(ff) else ff }) }
            if (key != null) state.updateSelected(key, upd) else state.updateSelected(f = upd)
        }
        // Each paint is a group of its own; several are numbered
        PropGroup {
        val many = n.fills.size > 1
        val header = many || f.type != FillType.IMAGE
        val photo = i == n.fills.lastIndex && state.selection.size == 1 && state.canTakeImageFill(n)
        fun removeFill() { state.updateSelected { nn -> nn.copy(fills = nn.fills.filterIndexed { j, _ -> j != i }) }; state.gradientIndex = -1 }
        if (header) PaintHeader(
            state, i, n.fills.size, if (many) tr("Fill ${i + 1}", "Заливка ${i + 1}") else if (f.type == FillType.SOLID) tr("Fill", "Заливка") else tr("Gradient", "Градиент"), f, f.visible,
            onToggle = { updFill(null) { it.copy(visible = !it.visible) } },
            onUp = { state.updateSelected { nn -> nn.copy(fills = nn.fills.swapped(i, i + 1)) }; state.gradientIndex = i + 1 },
            onRemove = { removeFill() },
            onPhoto = if (photo) ({ state.requestImageFill(n.id) }) else null,
        )
        run {
            // Text takes gradients too (painted through the glyphs)
            val opts = paintTypes()
            app.maket.ui.components.ConnectedToggle(
                opts.map { it.second }, opts.indexOfFirst { it.first == f.type }.coerceAtLeast(0),
                { k ->
                    updFill(null) { ff ->
                        val stops = ff.stops.ifEmpty { listOf(GradientStop(0f, ff.color or 0xFF000000), GradientStop(1f, 0xFFD0BCFF)) }
                        ff.copy(type = opts[k].first, stops = stops)
                    }
                },
                Modifier.padding(horizontal = H), height = 40.dp,
                // Photo: a small fifth option at the end of the row (Figma's image fill)
                extra = if (photo && !header) ({
                    app.maket.ui.components.Tip(tr("Fill with photo", "Заливка фото")) {
                        androidx.compose.material3.FilledTonalIconButton(onClick = { state.requestImageFill(n.id) }, modifier = Modifier.size(40.dp)) {
                            Icon(MaketIcons.Image, tr("Fill with photo", "Заливка фото"), Modifier.size(20.dp))
                        }
                    }
                }) else null,
            )
        }
        if (f.type == FillType.IMAGE) {
            ImageFillEditor(state, n, f, { key, g -> updFill(key?.let { "$it$i" }, g) }, remove = if (header) null else ({ removeFill() }))
        } else
        // Solid ↔ gradient swap fades and resizes instead of jumping (the whole panel used to re-layout in one frame)
        PaintSwap(f.type == FillType.SOLID) { solid ->
            if (solid) {
                PaintEditor(
                    state, f.color, f.visible, "fill$i",
                    onColor = { c, key -> updFill(key) { it.copy(color = c, varId = null) } },
                    onToggle = { updFill(null) { it.copy(visible = !it.visible) } },
                    onRemove = { removeFill() },
                    onCustom = { pick(ColorTarget.FillAt(i)) },
                    controls = !header,
                    inline = i == 0,
                )
                if (i > 0) VarBindRow(state, f.varId, f.color) { id -> state.bindFillVar(i, id) }
            } else {
                GradientEditor(state, f, "fill$i", onCustom = { stop -> pick(ColorTarget.StopAt(i, stop)) }) { key, g -> updFill(key, g) }
            }
        }
        if (i == n.fills.lastIndex && n.type != NodeType.TEXT && n.type != NodeType.IMAGE) {
            Row(Modifier.padding(horizontal = 4.dp)) {
                TextButton(onClick = { state.updateSelected { it.copy(fills = it.fills + Fill(0x33000000)) }; state.gradientIndex = n.fills.size }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Add another fill", "Ещё заливка"))
                }
            }
        }
        }
    }
    // Colours to take, apart from the tools that tune one
    n.fills.first().let { f ->
        if (f.type == FillType.SOLID) PaletteGroup(state, f.color, f.varId, { id -> state.bindFillVar(0, id) }) { c ->
            state.updateSelected("fill0-pick") { nn -> nn.copy(fills = nn.fills.mapIndexed { j, ff -> if (j == 0) ff.copy(color = c, varId = null) else ff }) }
        }
    }
    // Variable modes for the frame come after its paints
    if (n.type == NodeType.FRAME && state.document.varModes.isNotEmpty()) FrameModeRow(state, n)
    if (n.type != NodeType.GROUP) RecolourBlock(state, n, pick)
}

@Composable
private fun StrokeBody(state: EditorState, n: Node, pick: (ColorTarget) -> Unit) {
    if (n.strokes.isEmpty()) {
        Hint(tr("Add an outline around the layer.", "Добавьте контур вокруг слоя."))
        AddButton(tr("Add stroke", "Добавить обводку")) { state.updateSelected { it.copy(strokes = listOf(StrokeStyle(0xFF1D1B20, 1f))) } }
        return
    }
    n.strokes.forEachIndexed { i, s ->
        fun updS(key: String?, f: (StrokeStyle) -> StrokeStyle) {
            state.gradientIndex = i
            val u: (Node) -> Node = { nn -> nn.copy(strokes = nn.strokes.mapIndexed { j, ss -> if (j == i) f(ss) else ss }) }
            if (key != null) state.updateSelected(key, u) else state.updateSelected(f = u)
        }
        // Paint: solid or any gradient, exactly like a fill (Figma)
        val paintType = s.paint?.type ?: FillType.SOLID
        val opts = paintTypes()
        val header = true
        fun removeStroke() { state.updateSelected { nn -> nn.copy(strokes = nn.strokes.filterIndexed { j, _ -> j != i }) }; state.gradientIndex = -1 }
        if (header) PaintHeader(
            state, i, n.strokes.size, if (n.strokes.size > 1) tr("Stroke ${i + 1}", "Обводка ${i + 1}") else tr("Stroke", "Обводка"),
            (s.paint ?: Fill(s.color)).copy(color = s.color), s.visible,
            onToggle = { updS(null) { it.copy(visible = !it.visible) } },
            onUp = { state.updateSelected { nn -> nn.copy(strokes = nn.strokes.swapped(i, i + 1)) }; state.gradientIndex = i + 1 },
            onRemove = { removeStroke() },
        )
        SliderRow(tr("Weight", "Толщина"), s.width, 0f..48f, fieldRange = 0f..2000f) { v -> updS("stroke-width$i") { it.copy(width = v, sides = emptyList()) } }
        app.maket.ui.components.ConnectedToggle(
            opts.map { it.second }, opts.indexOfFirst { it.first == paintType }.coerceAtLeast(0),
            { k ->
                updS(null) { ss ->
                    val t = opts[k].first
                    if (t == FillType.SOLID) ss.copy(paint = ss.paint?.copy(type = FillType.SOLID))
                    else {
                        val base = ss.paint ?: Fill(ss.color)
                        val stops = base.stops.ifEmpty { listOf(GradientStop(0f, ss.color or 0xFF000000), GradientStop(1f, 0xFFD0BCFF)) }
                        ss.copy(paint = base.copy(type = t, stops = stops))
                    }
                }
            },
            Modifier.padding(horizontal = H), height = 40.dp,
        )
        if (paintType == FillType.SOLID) {
            PaintEditor(
                state, s.color, s.visible, "stroke$i",
                onColor = { c, key -> updS(key) { it.copy(color = c, varId = null) } },
                onToggle = { updS(null) { it.copy(visible = !it.visible) } },
                onRemove = { removeStroke() },
                onCustom = { pick(ColorTarget.StrokeAt(i)) },
                controls = !header,
                inline = i == 0,
            )
            if (i > 0) VarBindRow(state, s.varId, s.color) { id -> state.bindStrokeVar(i, id) }
        } else {
            val paint = s.paint ?: Fill(s.color)
            GradientEditor(state, paint.copy(visible = s.visible), "strokeg$i", onCustom = { stop -> pick(ColorTarget.StrokeStopAt(i, stop)) }) { key, g ->
                updS(key) { ss ->
                    val np = g((ss.paint ?: Fill(ss.color)).copy(visible = ss.visible))
                    // Visibility toggled in the gradient row belongs to the stroke itself
                    ss.copy(paint = np.copy(visible = true), visible = np.visible)
                }
            }
        }
        val open = n.type == NodeType.LINE || (n.type == NodeType.PATH && !n.closed)
        val text = n.type == NodeType.TEXT
        if (!open && !text) {
            GroupLabel(tr("Position", "Положение"))
            val pos = listOf(1 to tr("Inside", "Внутри"), 0 to tr("Center", "По центру"), 2 to tr("Outside", "Снаружи"))
            app.maket.ui.components.ConnectedToggle(
                pos.map { it.second }, pos.indexOfFirst { it.first == s.align }.coerceAtLeast(0),
                { k -> updS(null) { it.copy(align = pos[k].first) } },
                Modifier.padding(horizontal = H), height = 40.dp,
            )
        }
        if (!text) {
            // Figma's stroke details: corners, ends and dashes, each as one compact connected row
            if (!open) {
                GroupLabel(tr("Corners", "Углы"))
                val joins = listOf(tr("Sharp", "Острые"), tr("Round", "Круглые"), tr("Bevel", "Срезанные"))
                val jv = s.effectiveJoin(false)
                app.maket.ui.components.ConnectedToggle(joins, listOf(0, 1, 2).indexOf(jv), { k -> updS(null) { it.copy(join = k, round = false) } }, Modifier.padding(horizontal = H), height = 40.dp)
            } else {
                GroupLabel(tr("Ends", "Концы"))
                val caps = listOf(tr("None", "Нет"), tr("Round", "Круглые"), tr("Square", "Квадрат"))
                app.maket.ui.components.ConnectedToggle(caps, s.effectiveCap(true), { k -> updS(null) { it.copy(cap = k, round = false) } }, Modifier.padding(horizontal = H), height = 40.dp)
                if (i == 0) {
                    GroupLabel(tr("Arrows", "Стрелки"))
                    val arrows = listOf(tr("None", "Нет"), tr("Start", "В начале"), tr("End", "В конце"), tr("Both", "Обе"))
                    val av = (if (n.arrowStart) 1 else 0) + (if (n.arrowEnd) 2 else 0)
                    app.maket.ui.components.ConnectedToggle(arrows, av, { k ->
                        state.updateSelected { it.copy(arrowStart = k == 1 || k == 3, arrowEnd = k == 2 || k == 3) }
                    }, Modifier.padding(horizontal = H), height = 40.dp)
                }
            }
            GroupLabel(tr("Style", "Линия"))
            val dashOpts = listOf(tr("Solid", "Сплошная"), tr("Dashed", "Штрих"), tr("Dotted", "Точки"))
            val dashSel = when {
                s.dash <= 0f -> 0
                s.dash <= s.width * 0.6f + 0.01f && s.effectiveCap(open) == 1 -> 2
                else -> 1
            }
            app.maket.ui.components.ConnectedToggle(dashOpts, dashSel, { k ->
                updS(null) {
                    when (k) {
                        0 -> it.copy(dash = 0f, gap = 0f)
                        1 -> it.copy(dash = max(4f, it.width * 3f), gap = max(4f, it.width * 2f), cap = if (it.cap == 1 && dashSel == 2) 0 else it.cap)
                        // Dots: zero-ish dashes with round caps
                        else -> it.copy(dash = 0.01f, gap = max(3f, it.width * 2f), cap = 1)
                    }
                }
            }, Modifier.padding(horizontal = H), height = 40.dp)
            if (dashSel == 1) {
                FieldRow {
                    NumberField(tr("Dash", "Штрих"), s.dash, { v -> updS("dash$i") { it.copy(dash = v) } }, Modifier.weight(1f), min = 0.5f)
                    NumberField(tr("Gap", "Пробел"), s.gap, { v -> updS("gap$i") { it.copy(gap = v) } }, Modifier.weight(1f), min = 0.5f)
                }
            } else if (dashSel == 2) {
                FieldRow {
                    NumberField(tr("Gap", "Пробел"), s.gap, { v -> updS("gap$i") { it.copy(gap = v) } }, Modifier.weight(1f), min = 0.5f)
                }
            }
        }
    }
    n.strokes.first().let { s ->
        if ((s.paint?.type ?: FillType.SOLID) == FillType.SOLID) PaletteGroup(state, s.color, s.varId, { id -> state.bindStrokeVar(0, id) }) { c ->
            state.updateSelected("stroke0-pick") { nn -> nn.copy(strokes = nn.strokes.mapIndexed { j, ss -> if (j == 0) ss.copy(color = c, varId = null) else ss }) }
        }
    }
    // Several strokes stack, like Figma (e.g. a coloured ring with a hairline outside)
    Row(Modifier.propStart().padding(horizontal = 4.dp)) {
        TextButton(onClick = { state.updateSelected { it.copy(strokes = it.strokes + StrokeStyle(0x33000000, 1f, align = 2)) } }) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Add another stroke", "Ещё обводка"))
        }
    }
}

@Composable
private fun PaintSwap(solid: Boolean, content: @Composable (Boolean) -> Unit) {
    androidx.compose.animation.AnimatedContent(
        targetState = solid,
        transitionSpec = {
            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160, delayMillis = 60)))
                .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90)))
                .using(androidx.compose.animation.SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.spring(stiffness = 700f, dampingRatio = 1f) })
        },
        label = "paint",
    ) { s -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content(s) } }
}

/** A compact row at the end of Effects: styles bring fill, stroke, effects and corners in one tap. */
@Composable
private fun StylesShortcut(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK); state.stylesOpen = true },
        shape = app.maket.ui.theme.rounded(16.dp), color = if (app.maket.ui.theme.isExpressive) colors.surfaceContainerHighest else colors.surfaceContainerHigh,
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(48.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Palette, null, Modifier.size(20.dp), tint = colors.primary)
            Text(tr("Styles", "Стили"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 12.dp))
            Text(
                tr(" · the whole look in one tap", " · весь вид одним нажатием"), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f),
            )
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        }
    }
}

private fun paintTypes() = listOf(
    // Short names so all five fit one row without cutting
    FillType.SOLID to tr("Solid", "Цвет"),
    FillType.LINEAR to tr("Linear", "Линия"),
    FillType.RADIAL to tr("Radial", "Круг"),
    FillType.ANGULAR to tr("Angular", "Угол"),
    FillType.STAR to tr("Star", "Звезда"),
)

/** Settings of a configurable component, laid out like Pixel settings: groups, toggles, switches. */
@Composable
private fun ParamBody(state: EditorState, n: Node, comp: ParamComponent) {
    val values = comp.defaults + n.libProps
    fun set(k: String, v: String, coalesce: Boolean = false) =
        state.setComponentProps(n.id, comp, values + (k to v), if (coalesce) "prop-${n.id}-$k" else null)
    var iconFor by remember { mutableStateOf<String?>(null) }
    Row(Modifier.propStart().padding(horizontal = H), verticalAlignment = Alignment.CenterVertically) {
        Text(comp.title(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(if (isOneUi(comp.id)) "One UI" else if (comp.id.startsWith("ios-") || n.libKey?.startsWith("ios-") == true) "iOS 26" else "Material 3", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
    comp.props.filter { comp.visibleIf(it, values) }.forEach { p ->
        when (p) {
            is ChoiceProp -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.title(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
                    val labels = p.options.map { it.second() }
                    val sel = p.options.indexOfFirst { it.first == values[p.key] }.coerceAtLeast(0)
                    if (labels.sumOf { it.length } <= 30 && labels.size <= 5) {
                        app.maket.ui.components.ConnectedToggle(labels, sel, { set(p.key, p.options[it].first) }, Modifier.padding(horizontal = H), height = 40.dp)
                    } else {
                        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            p.options.forEachIndexed { i, (k, label) ->
                                app.maket.ui.components.TonalChip(
                                    selected = i == sel, onClick = { set(p.key, k) }, label = { Text(label()) },
                                    leadingIcon = if (i == sel) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null,
                                )
                            }
                        }
                    }
                }
            }
            is ToggleProp -> SwitchRow(p.title(), values[p.key] == "true") { set(p.key, it.toString()) }
            is NumberProp -> {
                val v = values[p.key]?.toFloatOrNull() ?: p.min
                SliderRow(p.title(), v, p.min..p.max, p.suffix) { set(p.key, it.roundToInt().toString(), coalesce = true) }
            }
            is TextProp -> {
                var text by remember(n.id, p.key) { mutableStateOf(values[p.key].orEmpty()) }
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { t -> text = t; set(p.key, t, coalesce = true) },
                    label = { Text(p.title()) },
                    singleLine = p.key != "body",
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = H),
                )
            }
            is IconProp -> {
                val name = values[p.key].orEmpty()
                val ic = if (isOneUi(comp.id)) basicIconByName(name) else iconByName(name)
                Row(
                    Modifier.padding(horizontal = H).fillMaxWidth().height(56.dp).clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable { iconFor = p.key }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val art = OneIcons.byName(name)
                    if (art != null) OneIconArt(art, Modifier.size(28.dp)) else if (ic != null) Icon(ic, null, Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(art?.title ?: iconAndLook(name).first.removePrefix(BasicIcons.PREFIX).replace('-', ' '), style = MaterialTheme.typography.bodyLarge)
                    }
                    Icon(Icons.Outlined.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    iconFor?.let { key ->
        IconPickerSheet(basic = isOneUi(comp.id), samsung = comp.id == "oui-seticon" || comp.id == "oui-list" && values["colored"] == "true", current = values[key], onLook = { set(key, it) }, onDismiss = { iconFor = null }) { name -> set(key, name); iconFor = null }
    }
    Hint(tr("Change any setting — the component is rebuilt in place, keeping its position.", "Меняйте любые параметры — компонент перестраивается на месте."))
}

/**
 * How the component moves in Play mode: Material 3's motion (Expressive or Standard springs, or none), its speed
 * (by default what the guidelines give its kind), the press state layer and ripple, the press squish / shape morph,
 * and whether a tap changes it at all.
 */
@Composable
private fun MotionBody(state: EditorState, n: Node) {
    val m = motionOf(n)
    val p = n.libProps
    val colors = MaterialTheme.colorScheme
    val ios = ownKit(n.libKey)
    val one = isOneUi(n.libKey)
    fun set(k: String, v: String) = state.updateSelected("motion-$k") { it.copy(libProps = it.libProps + (k to v)) }
    GroupLabel(tr("Animation in Play", "Анимация в режиме запуска"))
    // Styles as tiles, three to a row: the name and what it feels like (no truncation, wraps to two lines)
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        motionStylesFor(n.libKey).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { st ->
                    val on = st.key == m.style
                    Column(
                        Modifier.weight(1f).clip(MaterialTheme.shapes.large)
                            .background(if (on) colors.secondaryContainer else colors.surfaceContainerHigh)
                            .clickable { Haptics.play(Haptic.TICK); set("_motion", st.key) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(st.title(), style = MaterialTheme.typography.labelLarge, color = if (on) colors.onSecondaryContainer else colors.onSurface, maxLines = 1)
                        Text(st.note(), style = MaterialTheme.typography.bodySmall, color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, minLines = 2, maxLines = 3)
                    }
                }
            }
        }
    }
    if (!m.none) {
        Text(tr("Speed", "Скорость"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
        val sp = p["_speed"]?.takeIf { it.isNotEmpty() } ?: "auto"
        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MotionSpeeds.forEach { (k, label) ->
                val l = if (k == "auto" && one) tr("Like One UI", "Как в One UI") else if (k == "auto" && ios) tr("Like iOS", "Как в iOS") else label()
                app.maket.ui.components.TonalChip(selected = k == sp, onClick = { set("_speed", k) }, label = { Text(l, maxLines = 1, softWrap = false) },
                    leadingIcon = if (k == sp) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null)
            }
        }
    }
    if (!ios) {
        Text(tr("Press", "Нажатие"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
        val d = p["_depth"]?.takeIf { it.isNotEmpty() } ?: "normal"
        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PressDepths.forEach { (k, label) ->
                app.maket.ui.components.TonalChip(selected = k == d, onClick = { set("_depth", k); set("_press", (k != "none").toString()) }, label = { Text(label(), maxLines = 1, softWrap = false) },
                    leadingIcon = if (k == d) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null)
            }
        }
        SwitchRow(tr("Highlight and ripple", "Подсветка и волна"), m.ripple) { set("_ripple", it.toString()) }
    }
    SwitchRow(tr("Tap changes it", "Нажатие меняет его"), m.select) { set("_select", it.toString()) }
    Hint(
        if (m.none) tr("Changes show at once.", "Изменения показываются сразу.")
        else if (m.timed) (if (ios) tr("${m.durationMs} ms, ease in-out.", "${m.durationMs} мс, плавный разгон и торможение.") else tr("${m.durationMs} ms on the Emphasized curve.", "${m.durationMs} мс по кривой Emphasized."))
        else { val (dd, s) = m.spatial(); tr("Spring ${fmt(dd)} / ${s.roundToInt()}, colour 1 / ${m.effects().second.roundToInt()}.", "Пружина ${fmt(dd)} / ${s.roundToInt()}, цвет 1 / ${m.effects().second.roundToInt()}.") },
    )
}

/** Light / dark appearance of a Material component (like the iOS kit's): every role colour swaps scheme. */
@Composable
private fun AppearanceBody(state: EditorState, n: Node) {
    val dark = n.libProps["_dark"] == "true"
    GroupLabel(tr("Appearance", "Оформление"))
    app.maket.ui.components.ConnectedToggle(listOf(tr("Light", "Светлое"), tr("Dark", "Тёмное")), if (dark) 1 else 0, { i ->
        val want = i == 1
        if (want == dark) return@ConnectedToggle
        Haptics.play(Haptic.CLICK)
        val comp = componentFor(n.libKey)
        if (comp != null) state.setComponentProps(n.id, comp, comp.defaults + n.libProps + ("_dark" to want.toString()), null)
        else {
            val ids = state.nodes.descendantIds(n.id).toSet() + n.id
            val inside = state.nodes.filter { it.id in ids }.m3Appearance(want, n.libProps["_colors"]).associateBy { it.id }
            state.checkpoint()
            state.commit(state.nodes.map { x -> (inside[x.id] ?: x).let { if (it.id == n.id) it.copy(libProps = it.libProps + ("_dark" to want.toString())) else it } }, record = false)
        }
    }, Modifier.padding(horizontal = H), height = 40.dp)
    ComponentColorsRow(state, n, Modifier.padding(horizontal = H))
}

/**
 * Fill → Recolour: a colour or a gradient laid over the layer (photos too) inside its own pixels — kept with the fill
 * where it's looked for, stored as a colour-overlay effect.
 */
@Composable
private fun RecolourBlock(state: EditorState, n: Node, pick: (ColorTarget) -> Unit) {
    val all = n.allEffects()
    val i = all.indexOfFirst { it.type == EffectType.TINT }
    GroupLabel(tr("Recolour", "Перекраска"))
    if (i < 0) {
        // One tap to start: paint it whole (a PNG icon, a logo), keep the shading, a gradient, or an adjustment
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple(3, false, tr("Paint whole", "Окрасить целиком")), Triple(0, false, tr("Recolour", "Перекрасить")), Triple(0, true, tr("Gradient", "Градиентом")),
                Triple(4, false, tr("Invert", "Инверсия")), Triple(5, false, tr("Black & white", "Ч/Б")), Triple(6, false, tr("Sepia", "Сепия")),
            ).forEach { (mode, g, l) ->
                app.maket.ui.components.TonalChip(false, {
                    Haptics.play(Haptic.CLICK)
                    state.updateSelected { nn -> nn.copy(shadow = null, effects = nn.allEffects() + EffectType.TINT.defaultEffect().copy(mode = mode, color2 = if (g) 0xFFFFB4AB else 0x00000000)) }
                }, label = { Text(l, maxLines = 1, softWrap = false) }, leadingIcon = { Icon(if (g) Icons.Outlined.Gradient else MaketIcons.FxTint, null, Modifier.size(18.dp)) })
            }
        }
        if (n.type == NodeType.IMAGE) Hint(tr("Tints the photo but keeps its light and shade.", "Перекрашивает фото, сохраняя светотень."))
        return
    }
    val e = all[i]
    fun upd(key: String?, f: (Effect) -> Effect) {
        val u: (Node) -> Node = { nn -> nn.copy(shadow = null, effects = nn.allEffects().mapIndexed { j, x -> if (j == i) f(x) else x }) }
        if (key != null) state.updateSelected(key, u) else state.updateSelected(f = u)
    }
    ChipRow(listOf(3 to tr("Paint whole", "Целиком"), 0 to tr("Recolour", "Перекрасить"), 1 to tr("Multiply", "Умножение"), 2 to tr("Overlay", "Перекрытие"),
        4 to tr("Invert", "Инверсия"), 5 to tr("B&W", "Ч/Б"), 6 to tr("Sepia", "Сепия")), e.mode) { m -> upd(null) { it.copy(mode = m) } }
    if (e.mode >= 4) {
        SliderRow(tr("Strength", "Сила"), e.light, 0f..100f, "%") { v -> upd("tint-li") { it.copy(light = v.roundToInt().toFloat()) } }
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = { state.updateSelected { nn -> nn.copy(shadow = null, effects = nn.allEffects().filterIndexed { j, _ -> j != i }) } }) { Text(tr("Remove", "Убрать")) }
        }
        return
    }
    PaintEditor(state, e.color, e.visible, "tint", onColor = { c, key -> upd(key) { it.copy(color = c) } }, onToggle = { upd(null) { it.copy(visible = !it.visible) } },
        onRemove = { state.updateSelected { nn -> nn.copy(shadow = null, effects = nn.allEffects().filterIndexed { j, _ -> j != i }) } }, onCustom = { pick(ColorTarget.EffectColor(i)) })
    val grad = (e.color2 ushr 24) != 0L
    ChipRow(listOf(false to tr("One colour", "Один цвет"), true to tr("Gradient", "Градиент")), grad) { g -> upd(null) { it.copy(color2 = if (g) 0xFFFFB4AB else 0x00000000) } }
    if (grad) {
        PaintEditor(state, e.color2, e.visible, "tint-2", onColor = { c, key -> upd(key) { it.copy(color2 = c or 0xFF000000L) } }, onToggle = {}, onRemove = {}, onCustom = { pick(ColorTarget.EffectColor2(i)) }, controls = false)
        SliderRow(tr("Direction", "Направление"), e.angle, -180f..180f, "°") { v -> upd("tint-ang") { it.copy(angle = v.roundToInt().toFloat()) } }
    }
    SliderRow(tr("Strength", "Сила"), e.light, 0f..100f, "%") { v -> upd("tint-li") { it.copy(light = v.roundToInt().toFloat()) } }
}

/**
 * Chroma key: tap the photo preview with the eyedropper to pick the background colour; it goes transparent with a
 * soft edge (green / blue screen, a plain white or black backdrop). Live — the photo itself is kept.
 */
@Composable
private fun ChromaKeyBlock(state: EditorState, n: Node) {
    val colors = MaterialTheme.colorScheme
    val bmp = remember(n.imageId, state.document.images[n.imageId]?.length) { state.imageCache.get(n.imageId, state.document.images) } ?: return
    GroupLabel(tr("Remove background by colour", "Убрать фон по цвету"))
    val picking = state.eyedropper != null && state.eyedropperRaw
    fun take(c: Long) {
        // The layer by id: the pick lands on this photo whatever is selected by then; one undo step
        state.updateNode(n.id) { it.copy(chromaKey = (c and 0xFFFFFFL) or 0xFF000000L) }
    }
    Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // On the canvas, with a loupe; the photo below works too when the panel covers the canvas
        app.maket.ui.components.TonalChip(picking, {
            Haptics.play(Haptic.TICK)
            if (picking) { state.eyedropper = null; state.eyedropperRaw = false }
            else { state.eyedropperRaw = true; state.eyedropper = { c -> take(c) } }
        }, label = { Text(tr("Eyedropper", "Пипетка"), maxLines = 1) }, leadingIcon = { Icon(Icons.Outlined.Colorize, null, Modifier.size(18.dp)) })
        listOf(0xFF00B140 to tr("Green", "Зелёный"), 0xFF0047BB to tr("Blue", "Синий"), 0xFFFFFFFF to tr("White", "Белый"), 0xFF000000 to tr("Black", "Чёрный")).forEach { (c, l) ->
            app.maket.ui.components.TonalChip(n.chromaKey == c, { take(c) }, label = { Text(l, maxLines = 1) },
                leadingIcon = { Box(Modifier.size(14.dp).clip(CircleShape).background(c.toColor()).border(1.dp, colors.outlineVariant, CircleShape)) })
        }
    }
    if (picking) {
        val latestTake by androidx.compose.runtime.rememberUpdatedState(::take)
        Box(
            Modifier.padding(horizontal = H, vertical = 8.dp).fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.large)
                .background(colors.surfaceContainerHighest)
                .pointerInput(bmp) {
                    detectTapGestures { p ->
                        val bw = bmp.width.toFloat(); val bh = bmp.height.toFloat()
                        val k = min(size.width / bw, size.height / bh)
                        val x = ((p.x - (size.width - bw * k) / 2f) / k).toInt(); val y = ((p.y - (size.height - bh * k) / 2f) / k).toInt()
                        if (x !in 0 until bmp.width || y !in 0 until bmp.height) return@detectTapGestures
                        val px = IntArray(1)
                        val ok = runCatching { app.maket.platform.readPixelsArgb(bmp, px, x, y, 1, 1) }.isSuccess
                        state.eyedropper = null; state.eyedropperRaw = false
                        if (ok) { Haptics.play(Haptic.CONFIRM); latestTake(px[0].toLong()) }
                    }
                },
        ) { androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
        Hint(tr("Take the background colour on the canvas or tap it here.", "Возьмите цвет фона на холсте или нажмите на него здесь."))
    }
    if (n.chromaKey != 0L) {
        Row(Modifier.padding(horizontal = H), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(MaterialTheme.shapes.small).background(n.chromaKey.toColor()).border(1.dp, colors.outlineVariant, MaterialTheme.shapes.small))
            Spacer(Modifier.width(12.dp))
            Text("#" + n.chromaKey.toColor().toHex(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { state.updateSelected { it.copy(chromaKey = 0L) } }) { Text(tr("Off", "Выключить")) }
        }
        SliderRow(tr("Range", "Захват"), n.chromaTol * 100f, 1f..80f, "%") { v -> state.updateSelected("chroma-tol") { it.copy(chromaTol = v / 100f) } }
        SliderRow(tr("Soft edge", "Мягкий край"), n.chromaSoft * 100f, 1f..50f, "%") { v -> state.updateSelected("chroma-soft") { it.copy(chromaSoft = v / 100f) } }
    }
}

/** Library components: switch variant, edit texts and swap icons without digging into layers. */
@Composable
private fun ComponentBody(state: EditorState, n: Node) {
    if (n.isComponent || n.isComponentSet || n.mainId != null || state.selectedNodes.count { it.isComponent } >= 2 || (n.libKey == null && state.mainAround(n.id) != null)) {
        UserComponentBody(state, n)
        return
    }
    componentFor(n.libKey)?.let { comp ->
        ParamBody(state, n, comp)
        return
    }
    if (IosMaterials.any { it.key == n.libKey }) {
        MaterialBody(state, n)
        return
    }
    val item = AllLibrary.firstOrNull { it.key == n.libKey } ?: return
    val variants = item.variants()
    val colors = MaterialTheme.colorScheme
    if (variants.size > 1) {
        GroupLabel(tr("Variant", "Вариант"))
        Row(
            Modifier.fillMaxWidth().slidingRow().padding(horizontal = H),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            variants.forEach { v ->
                app.maket.ui.components.TonalChip(
                    selected = v.key == item.key,
                    onClick = { if (v.key != item.key) state.switchVariant(n.id, v) },
                    label = { Text(v.title()) },
                    leadingIcon = if (v.key == item.key) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null,
                )
            }
        }
    }
    val ids = state.nodes.descendantIds(n.id)
    val texts = state.nodes.filter { it.id in ids && it.type == NodeType.TEXT }
    if (texts.isNotEmpty()) {
        GroupLabel(tr("Texts", "Тексты"))
        texts.forEach { t ->
            var value by remember(t.id) { mutableStateOf(t.text) }
            androidx.compose.material3.OutlinedTextField(
                value = value,
                onValueChange = { v ->
                    value = v
                    state.commitCoalesced("comp-text-${t.id}", state.fitTexts(state.nodes.map { if (it.id == t.id) it.copy(text = v) else it }).normalized())
                },
                label = { Text(t.name) },
                singleLine = t.text.length < 40,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = H),
            )
        }
    }
    // Any small vector inside the component counts as an icon (named "Icon / …" or drawn by hand)
    val icons = state.nodes.filter { it.id in ids && it.type == NodeType.PATH && (it.name.startsWith("Icon / ") || (it.w <= 64f && it.h <= 64f && it.segs.isNotEmpty())) }
    val images = state.nodes.filter { it.id in ids && it.type == NodeType.IMAGE }
    if (images.isNotEmpty()) {
        GroupLabel(tr("Images", "Изображения"))
        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            images.forEach { im ->
                Column(
                    Modifier.clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHighest).clickable { state.requestReplaceImage(im.id) }.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val bmp = remember(im.imageId) { state.imageCache.get(im.imageId, state.document.images) }
                    if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.size(40.dp).clip(MaterialTheme.shapes.small), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    else Box(Modifier.size(40.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(tr("Replace", "Заменить"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
    if (icons.isNotEmpty()) {
        GroupLabel(tr("Icons", "Иконки"))
        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            icons.forEach { ic ->
                Column(
                    Modifier.clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHighest).clickable { state.swapIcon(ic.id) }.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val path = remember(ic.segs) { ic.copy(x = 0f, y = 0f).outline() }
                    val tint = colors.onSurface
                    androidx.compose.foundation.Canvas(Modifier.size(28.dp)) {
                        val k = size.width / max(ic.w, ic.h).coerceAtLeast(1f)
                        scale(k, k, Offset.Zero) { drawPath(path, tint) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(tr("Swap", "Заменить"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
    Hint(tr("Everything inside is ordinary layers — tap any of them on the canvas to fine-tune.", "Внутри обычные слои — нажмите на любой на холсте, чтобы донастроить."))
}

/** Gradient editor: preview bar with draggable stops, color of the selected stop, angle. */
@Composable
private fun GradientEditor(state: EditorState, f: Fill, key: String, onCustom: (Int) -> Unit, update: (String?, (Fill) -> Fill) -> Unit) {
    var selected by remember { mutableStateOf(0) }
    val stops = f.stops.ifEmpty { listOf(GradientStop(0f, f.color), GradientStop(1f, 0xFFD0BCFF)) }
    val sel = selected.coerceIn(0, stops.lastIndex)
    val colors = MaterialTheme.colorScheme
    val current by androidx.compose.runtime.rememberUpdatedState(stops)
    Box(Modifier.fillMaxWidth().padding(horizontal = H).height(56.dp)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .padding(vertical = 10.dp, horizontal = 14.dp)
                .clip(MaterialTheme.shapes.medium)
        ) {
            val sorted = stops.sortedBy { it.pos }
            drawRect(Brush.horizontalGradient(*sorted.map { it.pos to it.color.toColor() }.toTypedArray()))
        }
        // Stop handles
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(stops.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val w = size.width - 28.dp.toPx()
                        fun posOf(x: Float) = ((x - 14.dp.toPx()) / w).coerceIn(0f, 1f)
                        val near = current.indices.minByOrNull { kotlin.math.abs(current[it].pos - posOf(down.position.x)) } ?: 0
                        val tapPos = posOf(down.position.x)
                        val onHandle = kotlin.math.abs(current[near].pos - tapPos) * w < 20.dp.toPx()
                        if (onHandle) selected = near else {
                            // Tap on the bar adds a stop there
                            update(null) { ff -> ff.copy(stops = (ff.stops.ifEmpty { current } + GradientStop(tapPos, current[near].color))) }
                            selected = current.size
                        }
                        Haptics.play(Haptic.TICK)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            val p = posOf(ch.position.x)
                            val idx = selected
                            update("$key-stop") { ff -> ff.copy(stops = ff.stops.ifEmpty { current }.mapIndexed { j, s -> if (j == idx) s.copy(pos = p) else s }) }
                            ch.consume()
                        }
                    }
                }
        ) {
            val w = size.width - 28.dp.toPx()
            stops.forEachIndexed { j, st ->
                val x = 14.dp.toPx() + st.pos * w
                val c = Offset(x, size.height / 2f)
                drawCircle(Color.White, 11.dp.toPx(), c)
                drawCircle(st.color.toColor(), 8.dp.toPx(), c)
                drawCircle(if (j == sel) colors.primary else colors.outline, 11.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(if (j == sel) 2.5.dp.toPx() else 1.dp.toPx()))
            }
        }
    }
    val st = stops[sel]
    FieldRow {
        NumberField(
            tr("Stop", "Точка"),
            (st.pos * 100f).roundToInt().toFloat(),
            { v -> update("$key-pos") { ff -> ff.copy(stops = ff.stops.ifEmpty { stops }.mapIndexed { j, s -> if (j == sel) s.copy(pos = v / 100f) else s }) } },
            Modifier.weight(1f),
            min = 0f, max = 100f, suffix = "%",
        )
        FilledTonalButton(onClick = {
            // New stop halfway to the next one (or before the last), in a blend of their colours
            val sorted = stops.sortedBy { it.pos }
            val k = sorted.indexOf(st).coerceAtMost(sorted.size - 2)
            val a = sorted[k]
            val b = sorted[k + 1]
            val mid = GradientStop((a.pos + b.pos) / 2f, lerpArgb(a.color, b.color))
            update(null) { ff -> ff.copy(stops = ff.stops.ifEmpty { stops } + mid) }
            selected = stops.size
            Haptics.play(Haptic.TICK)
        }) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr("Stop", "Точка"))
        }
    }
    PaintEditor(
        state, st.color, f.visible, "$key-stopcolor",
        onColor = { c, k -> update(k) { ff -> ff.copy(stops = ff.stops.ifEmpty { stops }.mapIndexed { j, s -> if (j == sel) s.copy(color = c) else s }) } },
        onToggle = { update(null) { it.copy(visible = !it.visible) } },
        onRemove = {
            if (stops.size > 2) {
                update(null) { ff -> ff.copy(stops = ff.stops.ifEmpty { stops }.filterIndexed { j, _ -> j != sel }) }
                selected = 0
            } else Haptics.play(Haptic.REJECT)
        },
        onCustom = {
            // Make sure the stops exist in the model before opening the picker on one of them
            if (f.stops.isEmpty()) update(null) { it.copy(stops = stops) }
            onCustom(sel)
        },
        stop = true, canRemove = stops.size > 2,
    )
    if (f.type == FillType.STAR) {
        Hint(tr("On the canvas: circles — place and size, diamond — ray depth, dot — number of rays.", "На холсте: круги — место и размер, ромб — глубина лучей, точка — их число."))
        // Shape presets, then the fine controls
        val presets = listOf(
            Triple(tr("Diamond", "Ромб"), 4, 0.7071f), Triple(tr("Star", "Звезда"), 5, 0.45f), Triple(tr("Burst", "Взрыв"), 12, 0.6f),
            Triple(tr("Hexagon", "Шестиугольник"), 6, 1f), Triple(tr("Sparkle", "Искра"), 4, 0.25f), Triple(tr("Flower", "Цветок"), 8, 0.7f),
        )
        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { (label, p, inr) ->
                val on = f.points == p && kotlin.math.abs(f.inner - inr) < 0.01f
                app.maket.ui.components.TonalChip(on, { update(null) { it.copy(points = p, inner = inr, roundness = if (label == tr("Flower", "Цветок")) 0.8f else it.roundness) } },
                    label = { Text(label, maxLines = 1, softWrap = false) })
            }
        }
        SliderRow(tr("Points", "Лучи"), f.points.toFloat(), 3f..24f) { v -> update("$key-pts") { it.copy(points = v.roundToInt()) } }
        SliderRow(tr("Depth", "Глубина лучей"), (1f - f.inner) * 100f, 0f..95f, "%") { v -> update("$key-inner") { it.copy(inner = 1f - v / 100f) } }
        SliderRow(tr("Roundness", "Скругление"), f.roundness * 100f, 0f..100f, "%") { v -> update("$key-round") { it.copy(roundness = v / 100f) } }
        SliderRow(tr("Turn", "Поворот"), f.angle, 0f..360f, "°") { v ->
            update("$key-turn") { ff ->
                val c = ff.from ?: app.maket.model.Pt(0.5f, 0.5f)
                val len = ff.to?.let { kotlin.math.hypot(it.x - c.x, it.y - c.y) } ?: 0.5f
                val a = v * kotlin.math.PI.toFloat() / 180f
                ff.copy(angle = v, from = c, to = app.maket.model.Pt(c.x + kotlin.math.cos(a) * len, c.y + kotlin.math.sin(a) * len))
            }
        }
        SliderRow(tr("Size", "Размер"), ((f.from?.let { fr -> f.to?.let { kotlin.math.hypot(it.x - fr.x, it.y - fr.y) } } ?: 0.5f) * 100f), 5f..150f, "%") { v ->
            update("$key-size") { ff ->
                val c = ff.from ?: app.maket.model.Pt(0.5f, 0.5f)
                val a = ff.angle * kotlin.math.PI.toFloat() / 180f
                ff.copy(from = c, to = app.maket.model.Pt(c.x + kotlin.math.cos(a) * v / 100f, c.y + kotlin.math.sin(a) * v / 100f))
            }
        }
    }
    CompactSlider(tr("Opacity", "Непрозрачность"), f.opacity * 100f, 0f..100f, "%", default = 100f) { v -> update("$key-op") { it.copy(opacity = v / 100f) } }
    if (f.type == FillType.LINEAR) {
        SliderRow(tr("Angle", "Угол"), f.angle, 0f..360f, "°") { v -> update("$key-angle") { it.copy(angle = v, from = null, to = null) } }
        ChipRow(listOf(0f, 45f, 90f, 135f, 180f).map { it to "${it.toInt()}°" }, f.angle) { v -> update(null) { it.copy(angle = v, from = null, to = null) } }
    }
    if (app.maket.ui.Tips.enabled) Text(
        tr("Tap the bar to add a stop, drag stops to move them. On the canvas, drag the two handles to place the gradient.", "Нажмите на полосу — новая точка, тяните точки, чтобы сдвинуть. На холсте тяните два маркера, чтобы задать направление и размер."),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = H),
    )
}

@Composable
private fun ImageBody(state: EditorState, n: Node) {
    ChipRow(listOf(
        ImageScale.FILL to tr("Fill", "Заполнить"),
        ImageScale.FIT to tr("Fit", "Вписать"),
        ImageScale.CROP to tr("Crop", "Обрезка"),
        ImageScale.STRETCH to tr("Stretch", "Растянуть"),
        ImageScale.TILE to tr("Tile", "Плитка"),
    ), n.imageScale) { state.setImageScale(it) }
    if (n.imageScale == ImageScale.TILE) CompactSlider(tr("Tile size", "Размер плитки"), n.imageTile * 100f, 5f..200f, "%", default = 100f, fieldMax = 2000f) { v -> state.updateSelected("img-tile") { it.copy(imageTile = v / 100f) } }
    Hint(
        when (n.imageScale) {
            ImageScale.FILL -> tr("Covers the layer, cropping the longer side.", "Заполняет слой, обрезая длинную сторону.")
            ImageScale.FIT -> tr("Whole picture is visible, never cropped.", "Картинка видна целиком и не обрезается.")
            ImageScale.STRETCH -> tr("Squeezes the picture to exactly the layer size.", "Сжимает картинку точно под размер слоя.")
            ImageScale.CROP -> tr("Works like a mask: resizing only changes the visible window, the picture stays put.", "Работает как маска: размер меняет только видимую область, картинка остаётся на месте.")
            ImageScale.TILE -> tr("Repeats the picture at its own size.", "Повторяет картинку в её размере.")
        }
    )
    // What people do to a photo first: swap it, turn it, mirror it, give it back its own shape
    if (n.video == null) app.maket.ui.components.ConnectedIcons(listOf(
        app.maket.ui.components.ConnectedIcon(Icons.Outlined.SwapHoriz, tr("Replace image", "Заменить изображение"), onClick = { state.requestReplaceImage(n.id) }),
        app.maket.ui.components.ConnectedIcon(Icons.Outlined.RotateRight, tr("Rotate the picture 90°", "Повернуть картинку на 90°"), onClick = {
            Haptics.play(Haptic.TICK)
            state.updateSelected { nn ->
                val t = nn.copy(imageTurn = (nn.imageTurn + 1) % 4)
                // A cropped picture turns about its own middle
                if (nn.imageScale == ImageScale.CROP && nn.imgW > 0f) t.copy(imgX = nn.imgX + (nn.imgW - nn.imgH) / 2f, imgY = nn.imgY + (nn.imgH - nn.imgW) / 2f, imgW = nn.imgH, imgH = nn.imgW) else t
            }
        }),
        app.maket.ui.components.ConnectedIcon(Icons.Outlined.Flip, tr("Mirror", "Отразить"), selected = n.flipX, onClick = { Haptics.play(Haptic.TICK); state.updateSelected { it.copy(flipX = !it.flipX) } }),
        app.maket.ui.components.ConnectedIcon(Icons.Outlined.AspectRatio, tr("Original proportions", "Исходные пропорции"), onClick = { state.resetImageSize() }),
    ), Modifier.fillMaxWidth().padding(horizontal = H), height = 44.dp)
    CompactSlider(tr("Opacity", "Непрозрачность"), n.imageOpacity * 100f, 0f..100f, "%", default = 100f) { v -> state.updateSelected("img-op") { it.copy(imageOpacity = v / 100f) } }
    PhotoAdjustBlock(state, n.imageId, n.photoAdjust, "img") { key, g ->
        val u: (Node) -> Node = { nn -> if (nn.type == NodeType.IMAGE) nn.withPhotoAdjust(g(nn.photoAdjust)) else nn }
        if (key != null) state.updateSelected(key, u) else state.updateSelected(f = u)
    }
}

/** The video of a layer: played right here, trimmed, and told when to start, what to do at the end, how loud and how fast. */
@Composable
private fun VideoBody(state: EditorState, n: Node) {
    val v = n.video ?: return
    val colors = MaterialTheme.colorScheme
    val stage = state.videos
    val playing = stage?.isPlaying(n.id) == true
    val here = stage?.position(n.id) ?: v.from
    if (!remember(v.file) { app.maket.data.VideoStore.has(v.file) }) {
        Text(
            tr("The video file isn’t on this device: only its first picture came along. Replace it to play.", "Файла видео нет на этом устройстве: пришёл только первый кадр. Замените видео, чтобы оно играло."),
            style = MaterialTheme.typography.bodyMedium, color = colors.error, modifier = Modifier.padding(horizontal = H),
        )
    }
    SwitchRow(tr("Video on", "Видео включено"), v.on) { on -> if (!on) stage?.pause(n.id); state.setVideo { it.copy(on = on) } }
    // The player: play, the time line with the part that plays, the time
    Row(Modifier.fillMaxWidth().padding(horizontal = H), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        app.maket.ui.components.Tip(if (playing) tr("Pause", "Пауза") else tr("Play on the canvas", "Включить на холсте")) {
            androidx.compose.material3.FilledTonalIconButton(onClick = { Haptics.play(Haptic.CLICK); state.previewVideo(n.id) }) {
                Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null)
            }
        }
        Slider(
            value = here.coerceIn(0f, v.length.coerceAtLeast(0.1f)), valueRange = 0f..v.length.coerceAtLeast(0.1f), modifier = Modifier.weight(1f),
            onValueChange = { t -> if (stage?.isOpen(n.id) != true) { state.previewVideo(n.id); stage?.pause(n.id) }; stage?.seek(n.id, t) },
        )
        Text(clock(here) + " / " + clock(v.length), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
    }
    GroupLabel(tr("Part that plays", "Какой кусок играет"))
    androidx.compose.material3.RangeSlider(
        value = v.from.coerceIn(0f, v.length)..v.until, valueRange = 0f..v.length.coerceAtLeast(0.1f), modifier = Modifier.fillMaxWidth().padding(horizontal = H),
        onValueChange = { r ->
            val from = r.start; val to = r.endInclusive.coerceAtLeast(from + 0.1f)
            state.setVideo("video-trim") { it.copy(from = if (from < 0.05f) 0f else from, to = if (to > it.length - 0.05f) 0f else to) }
        },
    )
    Text(tr("From ${clock(v.from)} to ${clock(v.until)}", "С ${clock(v.from)} до ${clock(v.until)}"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
    GroupLabel(tr("Starts in Play mode", "Когда включается в просмотре"))
    ChipRow(listOf(
        app.maket.model.VideoStart.SCREEN to tr("With the screen", "Вместе с экраном"),
        app.maket.model.VideoStart.DELAY to tr("After a delay", "Через время"),
        app.maket.model.VideoStart.TAP to if (isDesktopPlatform) tr("On click", "По клику") else tr("On tap", "По нажатию"),
        app.maket.model.VideoStart.HOVER to tr("Under the mouse", "При наведении"),
        app.maket.model.VideoStart.ACTION to tr("By an interaction", "По действию"),
    ), v.start, wrap = true) { s -> state.setVideo { it.copy(start = s) } }
    if (v.start == app.maket.model.VideoStart.DELAY) CompactSlider(tr("Delay", "Задержка"), v.delay.toFloat(), 0f..10000f, tr(" ms", " мс"), default = 500f, fieldMax = 60000f, fieldWidth = 104.dp) { d -> state.setVideo("video-delay") { it.copy(delay = d.roundToInt()) } }
    if (v.start == app.maket.model.VideoStart.ACTION) Hint(tr("Give any layer an interaction “Play video” in the Prototype tab.", "Дайте любому слою действие «Видео: включить» на вкладке «Прототип»."))
    GroupLabel(tr("At the end", "Когда закончится"))
    ChipRow(listOf(
        app.maket.model.VideoEnd.LOOP to tr("Again from the start", "По кругу"),
        app.maket.model.VideoEnd.STOP to tr("Stay on the last frame", "Замереть на последнем кадре"),
        app.maket.model.VideoEnd.REWIND to tr("Back to the first frame", "Вернуться к первому кадру"),
    ), v.end, wrap = true) { e -> state.setVideo { it.copy(end = e) } }
    if (v.sound) {
        SwitchRow(tr("Sound", "Звук"), !v.muted) { on -> state.setVideo { it.copy(muted = !on) } }
        if (!v.muted) CompactSlider(tr("Volume", "Громкость"), v.volume * 100f, 0f..100f, "%", default = 100f) { x -> state.setVideo("video-volume") { it.copy(volume = x / 100f) } }
    }
    CompactSlider(tr("Speed", "Скорость"), v.speed * 100f, 25f..300f, "%", default = 100f, stops = listOf(50f, 150f, 200f)) { x -> state.setVideo("video-speed") { it.copy(speed = x / 100f) } }
    SwitchRow(if (isDesktopPlatform) tr("Click pauses and plays", "Клик ставит на паузу и включает") else tr("Tap pauses and plays", "Нажатие ставит на паузу и включает"), v.tap) { on -> state.setVideo { it.copy(tap = on) } }
    SwitchRow(tr("Go on where it stopped", "Продолжать с того же места"), v.resume) { on -> state.setVideo { it.copy(resume = on) } }
    app.maket.ui.components.ConnectedIcons(listOf(
        app.maket.ui.components.ConnectedIcon(Icons.Outlined.SwapHoriz, tr("Replace video", "Заменить видео"), onClick = { state.pickVideo?.invoke(n.id) }),
        app.maket.ui.components.ConnectedIcon(Icons.Outlined.Replay, tr("Play from the start", "Включить с начала"), onClick = {
            Haptics.play(Haptic.CLICK)
            if (stage?.isOpen(n.id) != true) state.previewVideo(n.id) else { stage.seek(n.id, v.from); stage.play(n.id) }
        }),
        app.maket.ui.components.ConnectedIcon(Icons.Outlined.AspectRatio, tr("Original proportions", "Исходные пропорции"), onClick = { state.resetImageSize() }),
    ), Modifier.fillMaxWidth().padding(horizontal = H), height = 44.dp)
    HorizontalDivider(Modifier.padding(horizontal = H, vertical = 4.dp), color = colors.outlineVariant)
}

/** One line per setting: its name, the slider, the value (a tap on the name puts it back). */
@Composable
private fun CompactSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, suffix: String = "", default: Float = 0f, fieldMax: Float = range.endInclusive,
    stops: List<Float> = emptyList(), fieldWidth: androidx.compose.ui.unit.Dp = 68.dp, onChange: (Float) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val changed = kotlin.math.abs(value - default) > 0.01f
    val per = (range.endInclusive - range.start) / 240f
    Row(Modifier.fillMaxWidth().padding(horizontal = H).height(44.dp).mouseScrub(value, range, per) { onChange(it.roundToInt().toFloat()) }, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.mouseScrub(value, range, per, left = true) { onChange(it.roundToInt().toFloat()) }.width(112.dp).height(36.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = changed) { Haptics.play(Haptic.TICK); onChange(default) },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.padding(end = 8.dp)) { app.maket.ui.components.FitText(label, MaterialTheme.typography.bodyMedium, if (changed) colors.primary else colors.onSurface) }
        }
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = { v ->
            // A field being typed in lets go of the keyboard: what is typed there counts first, then the slider
            if (app.maket.ui.components.Typing.on) focus.clearFocus()
            // The neutral value (and any marked one) catches the finger
            val reach = (range.endInclusive - range.start) * 0.014f
            val stop = (stops + default).firstOrNull { kotlin.math.abs(v - it) < reach }
            val nv = stop ?: v.roundToInt().toFloat()
            if (nv != value) { if (stop != null) Haptics.play(Haptic.TICK); onChange(nv) }
        }, valueRange = range, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        NumberField("", value, onChange, Modifier.width(fieldWidth), min = range.start, max = fieldMax, suffix = suffix)
    }
}

/** Every colour adjustment of a photo (a layer's or a fill's), with one tap to fix it by itself or to put it all back. */
@Composable
private fun PhotoAdjustBlock(state: EditorState, imageId: String?, a: app.maket.model.ImageAdjust, key: String, update: (String?, (app.maket.model.ImageAdjust) -> app.maket.model.ImageAdjust) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = H, end = 8.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Adjust", "Коррекция"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (!a.isZero) TextButton(onClick = { Haptics.play(Haptic.CLICK); update(null) { app.maket.model.ImageAdjust.None } }) { Text(tr("Reset", "Сбросить")) }
        TextButton(onClick = {
            val bmp = state.imageCache.get(imageId, state.document.images) ?: return@TextButton
            Haptics.play(Haptic.CONFIRM)
            val auto = autoAdjust(bmp)
            update(null) { auto }
        }) { Icon(Icons.Outlined.AutoFixHigh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Auto", "Авто")) }
    }
    val full = -100f..100f
    CompactSlider(tr("Exposure", "Экспозиция"), a.exposure, full) { v -> update("$key-exp") { it.copy(exposure = v) } }
    CompactSlider(tr("Contrast", "Контраст"), a.contrast, full) { v -> update("$key-con") { it.copy(contrast = v) } }
    CompactSlider(tr("Highlights", "Света"), a.highlights, full) { v -> update("$key-hi") { it.copy(highlights = v) } }
    CompactSlider(tr("Shadows", "Тени"), a.shadows, full) { v -> update("$key-sh") { it.copy(shadows = v) } }
    CompactSlider(tr("Saturation", "Насыщенность"), a.saturation, full) { v -> update("$key-sat") { it.copy(saturation = v) } }
    CompactSlider(tr("Vibrance", "Сочность"), a.vibrance, full) { v -> update("$key-vib") { it.copy(vibrance = v) } }
    CompactSlider(tr("Temperature", "Температура"), a.temperature, full) { v -> update("$key-tmp") { it.copy(temperature = v) } }
    CompactSlider(tr("Tint", "Оттенок"), a.tint, full) { v -> update("$key-tint") { it.copy(tint = v) } }
    CompactSlider(tr("Hue", "Сдвиг цвета"), a.hue, -180f..180f, "°") { v -> update("$key-hue") { it.copy(hue = v) } }
    CompactSlider(tr("Sharpness", "Резкость"), a.sharpness, 0f..100f) { v -> update("$key-sharp") { it.copy(sharpness = v) } }
}

@Composable
private fun VectorBody(state: EditorState, n: Node) {
    // An icon: its other styles are a tap away, and any other icon behind the button
    if (n.type == NodeType.PATH && n.name.isIconLayer()) {
        iconPackOf(n.name, state.iconKit ?: state.libraryKit)?.let { pack -> SameIconRow(state, n.name, pack) }
        Row(Modifier.padding(horizontal = H)) {
            FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); state.swapIcon(n.id) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Replace icon", "Заменить иконку"))
            }
        }
    }
    if (n.type == NodeType.PATH && n.segs.isNotEmpty() && n.segs.contours().size > 1) {
        Hint(tr("This vector has several contours. Split it into separate vectors to edit their points.", "В векторе несколько контуров. Разделите его на отдельные векторы, чтобы менять точки."))
        Row(Modifier.padding(horizontal = H)) {
            FilledTonalButton(onClick = { state.splitContours() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.CallSplit, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Split contours", "Разделить контуры"))
            }
        }
        return
    }
    Row(Modifier.padding(horizontal = H)) {
        FilledTonalButton(onClick = { state.startPointEditing(n.id) }, modifier = Modifier.fillMaxWidth()) {
            Icon(MaketIcons.Vector, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Edit points", "Редактировать точки"))
        }
    }
    Hint(tr("Drag points and their handles. Tap a midpoint to add a point, double-tap a point to switch between corner and smooth, long press to delete.", "Тяните точки и их усики. Середина отрезка — новая точка, двойной тап — угол или плавная, долгое нажатие — удалить."))
    if (n.type == NodeType.PATH && n.segs.isEmpty()) {
        val smoothNow = n.smooth || (n.points.isNotEmpty() && n.points.all { it.m != 0 })
        SwitchRow(tr("Smooth all points", "Сгладить все точки"), smoothNow) { v ->
            state.updateSelected { nn ->
                val pts = if (v) nn.points.indices.map { autoHandles(nn.points.map { p -> p.copy(ix = 0f, iy = 0f, ox = 0f, oy = 0f) }, nn.closed, it).copy(m = 1, r = nn.points[it].r) }
                else nn.points.map { it.copy(ix = 0f, iy = 0f, ox = 0f, oy = 0f, m = 0) }
                nn.copy(points = pts, smooth = false).let { if (it.rotation == 0f) it.normalizedPath() else it }
            }
        }
        SwitchRow(tr("Closed shape", "Замкнутый контур"), n.closed) { v ->
            state.updateSelected { it.copy(closed = v, fills = if (v && it.fills.isEmpty()) listOf(Fill(0xFFD9D9D9)) else it.fills) }
        }
    }
}

// ---------------------------------------------------------------- text

@Composable
private fun TextBody(state: EditorState, n: Node) {
    // What it says, a tap away from being typed over
    Row(
        Modifier.padding(horizontal = H).fillMaxWidth().height(56.dp).then(app.maket.ui.components.fieldContainer(false)).clickable { Haptics.play(Haptic.CLICK); state.startTextEditing(n.id) }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("Edit text", "Изменить текст"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(n.text.replace('\n', ' ').ifBlank { "…" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Icon(Icons.Outlined.Edit, null, tint = MaterialTheme.colorScheme.primary)
    }
    var fontsOpen by remember { mutableStateOf(false) }
    val fontVersion by FontRegistry.version
    Row(
        Modifier
            .padding(horizontal = H)
            .fillMaxWidth()
            .height(56.dp)
            .then(app.maket.ui.components.fieldContainer(false))
            .clickable { fontsOpen = true }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("Font", "Шрифт"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                n.fontTitle() + if (fontVersion < 0) "" else "",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontRegistry.family(n.fontFamily, n.fontSize) ?: n.font.family()),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Outlined.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (fontsOpen) FontPickerSheet(state) { fontsOpen = false }
    SliderRow(tr("Font size", "Размер шрифта"), n.fontSize, 6f..200f, fieldRange = 1f..5000f) { v -> state.updateSelected("font-size") { it.sized(v) } }
    WeightPicker(n) { w -> state.updateSelected { it.copy(fontWeight = w) }; state.refitTexts() }
    // The side it keeps to and its style, one beside the other
    FieldRow {
        val opts = listOf(
            TextAlignment.LEFT to Icons.AutoMirrored.Outlined.FormatAlignLeft,
            TextAlignment.CENTER to Icons.Outlined.FormatAlignCenter,
            TextAlignment.RIGHT to Icons.AutoMirrored.Outlined.FormatAlignRight,
        )
        app.maket.ui.components.ConnectedIcons(
            opts.map { (al, ic) -> app.maket.ui.components.ConnectedIcon(ic, when (al) { TextAlignment.CENTER -> tr("Centre", "По центру"); TextAlignment.RIGHT -> tr("Right", "Справа"); else -> tr("Left", "Слева") }, selected = n.textAlign == al, onClick = { state.updateSelected { it.copy(textAlign = al) } }) },
            Modifier.weight(1f), height = 44.dp,
        )
        app.maket.ui.components.ConnectedIcons(
            listOf(
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.FormatItalic, tr("Italic", "Курсив"), selected = n.italic, onClick = { state.updateSelected { it.copy(italic = !n.italic) }; state.refitTexts() }),
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.FormatUnderlined, tr("Underline", "Подчёркнутый"), selected = n.textDecoration and 1 != 0, onClick = { state.updateSelected { it.copy(textDecoration = it.textDecoration xor 1) } }),
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.FormatStrikethrough, tr("Strikethrough", "Зачёркнутый"), selected = n.textDecoration and 2 != 0, onClick = { state.updateSelected { it.copy(textDecoration = it.textDecoration xor 2) } }),
            ),
            Modifier.weight(1f), height = 44.dp,
        )
    }
    // Letter case, like Figma's type details
    app.maket.ui.components.ConnectedToggle(
        listOf("Aa", "AA", "aa", "Aa Bb"), n.textCase.coerceIn(0, 3),
        { k -> state.updateSelected { it.copy(textCase = k) }; state.refitTexts() },
        Modifier.padding(horizontal = H), height = 40.dp,
    )
    FieldRow {
        NumberField(tr("Line", "Строка"), n.lineHeight, { v -> state.updateSelected("line-height") { it.copy(lineHeight = v) } }, Modifier.weight(1f), min = 0f)
        NumberField(tr("Letter", "Буквы"), n.letterSpacing, { v -> state.updateSelected("letter") { it.copy(letterSpacing = v) } }, Modifier.weight(1f), min = -50f, max = 100f, step = 0.1f)
    }
    if ('\n' in n.text || n.paragraphGap != 0f) FieldRow {
        NumberField(tr("Between paragraphs", "Между абзацами"), n.paragraphGap, { v -> state.updateSelected("para-gap") { it.copy(paragraphGap = v) } }, Modifier.weight(1f), min = 0f)
    }
    if (!n.autoWidth) SwitchRow(tr("Cut long text off with “…”", "Обрезать длинный текст с «…»"), n.maxLines > 0) { v -> state.updateSelected { it.copy(maxLines = if (v) 1 else 0) } }
    if (!n.autoWidth && n.maxLines > 0) FieldRow {
        NumberField(tr("Lines at most", "Не больше строк"), n.maxLines.toFloat(), { v -> state.updateSelected("max-lines") { it.copy(maxLines = v.toInt().coerceIn(1, 999)) } }, Modifier.weight(1f), min = 1f, max = 999f)
    }
    SwitchRow(tr("Auto width", "Автоширина"), n.autoWidth) { v -> state.updateSelected { it.copy(autoWidth = v) } }
    // Figma's "Outline text": glyphs become an editable vector (for logos, lettering, print)
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { state.textToVector() }) {
            Icon(MaketIcons.Vector, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Convert to vector", "Перевести в вектор"))
        }
    }
}

// ---------------------------------------------------------------- layout

@Composable
private fun LayoutBody(state: EditorState, n: Node, count: Int) {
    val b = state.selectionBounds
    val single = count == 1 && n.type != NodeType.GROUP
    // Figma's alignment row: one layer lines up inside its frame or group, several line up with each other
    val canAlign = count >= 2 || n.parentId != null
    // (a screen lying on the page by itself has nothing to line up with)
    if (canAlign) PropGroup(if (count >= 2) tr("Align selection", "Выровнять выделенное") else tr("Align in parent", "Выровнять в родителе")) {
    Row(Modifier.fillMaxWidth().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        app.maket.ui.components.ConnectedIcons(listOf(
            app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.AlignHorizontalLeft, tr("Align left", "По левому краю"), enabled = canAlign, onClick = { state.align(AlignOp.LEFT) }),
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.AlignHorizontalCenter, tr("Align horizontal centers", "По центру по горизонтали"), enabled = canAlign, onClick = { state.align(AlignOp.HCENTER) }),
            app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.AlignHorizontalRight, tr("Align right", "По правому краю"), enabled = canAlign, onClick = { state.align(AlignOp.RIGHT) }),
        ), Modifier.weight(1f), height = 40.dp)
        app.maket.ui.components.ConnectedIcons(listOf(
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.AlignVerticalTop, tr("Align top", "По верхнему краю"), enabled = canAlign, onClick = { state.align(AlignOp.TOP) }),
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.AlignVerticalCenter, tr("Align vertical centers", "По центру по вертикали"), enabled = canAlign, onClick = { state.align(AlignOp.VCENTER) }),
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.AlignVerticalBottom, tr("Align bottom", "По нижнему краю"), enabled = canAlign, onClick = { state.align(AlignOp.BOTTOM) }),
        ), Modifier.weight(1f), height = 40.dp)
    }
    }
    PropGroup {
    FieldRow {
        NumberField("X", if (single) n.x else b?.left ?: 0f, { state.setGeometry(x = it) }, Modifier.weight(1f))
        NumberField("Y", if (single) n.y else b?.top ?: 0f, { state.setGeometry(y = it) }, Modifier.weight(1f))
    }
    FieldRow {
        val cw = if (single) n.w else b?.width ?: 0f
        val ch = if (single) n.h else b?.height ?: 0f
        val textBox = single && n.type == NodeType.TEXT
        NumberField(tr("W", "Ш"), cw, { v ->
            if (state.lockAspect && cw > 0.01f && !textBox) state.setGeometry(w = v, h = ch * v / cw) else state.setGeometry(w = v)
        }, Modifier.weight(1f), min = 0f)
        // Proportions lock between the two sizes, like Figma's chain
        val lockColors = MaterialTheme.colorScheme
        val lockBg by animateColorAsState(if (state.lockAspect) lockColors.secondaryContainer else Color.Transparent, label = "lock")
        Box(
            // (48 dp high for the finger, the circle in it as it was)
            Modifier.size(width = 40.dp, height = 48.dp).clip(RoundedCornerShape(20.dp))
                .clickable(enabled = !textBox) { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); state.toggleLockAspect() }
                .semantics { contentDescription = tr("Keep proportions", "Сохранять пропорции") },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(lockBg), contentAlignment = Alignment.Center) {
                Icon(
                    if (state.lockAspect) Icons.Outlined.Link else Icons.Outlined.LinkOff, null, Modifier.size(18.dp),
                    tint = if (state.lockAspect) lockColors.onSecondaryContainer else lockColors.onSurfaceVariant,
                )
            }
        }
        NumberField(tr("H", "В"), ch, { v ->
            if (state.lockAspect && ch > 0.01f) state.setGeometry(w = cw * v / ch, h = v) else state.setGeometry(h = v)
        }, Modifier.weight(1f), min = 0f, enabled = !textBox)
    }
    FieldRow {
        NumberField("°", n.rotation, { state.setRotation(it) }, Modifier.weight(1f), min = -36000f, max = 36000f, enabled = single)
        app.maket.ui.components.ConnectedIcons(listOf(
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.RotateRight, tr("Rotate 90°", "Повернуть на 90°"), enabled = single, onClick = { state.setRotation(n.rotation + 90f) }),
            app.maket.ui.components.ConnectedIcon(Icons.Outlined.Flip, tr("Flip horizontal", "Отразить по горизонтали"), onClick = { state.flip(true) }),
            app.maket.ui.components.ConnectedIcon(FlipVerticalIcon, tr("Flip vertical", "Отразить по вертикали"), onClick = { state.flip(false) }),
        ), height = 44.dp, fill = false, itemWidth = 46.dp)
    }
    }
    // A device placed as an object: what is on its screen, without digging for it
    if (n.type == NodeType.GROUP && count == 1) state.nodes.firstOrNull { it.parentId == n.id && it.liveOf != null }?.let { LiveBlock(state, it) }
    // Constraints: how this layer follows its frame when the frame is resized (Figma)
    val parentFrame = n.parentId?.let { state.nodeMap[it] }?.takeIf { it.type == NodeType.FRAME && (it.layout == null || it.layout.direction == app.maket.model.LayoutDirection.NONE) }
    if (count == 1 && parentFrame != null) {
        PropGroup(tr("Constraints", "Ограничения")) {
            ConstraintPicker(n.constraintH, n.constraintV, { v -> state.updateSelected { it.copy(constraintH = v) } }, { v -> state.updateSelected { it.copy(constraintV = v) } })
        }
    }
    if (n.type == NodeType.FRAME && count == 1) {
        PropGroup(tr("Resize to device", "Размер устройства")) {
            ChipRow(FramePresets.map { it to it.name }, FramePresets.firstOrNull { it.w == n.w && it.h == n.h }) { p ->
                state.setGeometry(w = p.w, h = p.h)
            }
            // A body around this very screen, when it is a device's
            val device = app.maket.model.DeviceSpec.matching(n.w, n.h, n.name)
            if (device != null && n.parentId == null) {
                val scope = rememberCoroutineScope()
                var busy by remember { mutableStateOf(false) }
                val has = state.nodes.any { it.mockOf == n.id }
                Row(Modifier.padding(horizontal = H)) {
                    FilledTonalButton(onClick = {
                        Haptics.play(Haptic.CLICK)
                        if (has) state.commit(state.nodes.filter { it.mockOf != n.id })
                        else { busy = true; scope.launch { state.addMockup(device, lastMockFinish); busy = false } }
                    }, enabled = !busy) {
                        Icon(Icons.Outlined.Smartphone, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (has) tr("Remove the mockup", "Убрать рамку") else tr("Add a mockup", "Добавить рамку"))
                    }
                }
            }
            SwitchRow(tr("Clip content", "Обрезать содержимое"), n.clip) { v -> state.updateSelected { it.copy(clip = v) } }
        }
    }
}

/**
 * Figma's constraint widget: a small frame with the layer in it; tap a side to pin it, tap both sides to stretch,
 * the middle to centre. Plus the full list as chips for "scale".
 */
@Composable
private fun ConstraintPicker(h: Int, v: Int, onH: (Int) -> Unit, onV: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainerHighest)) {
            fun on(axis: Int, side: Int) = if (axis == 0) (h == side || h == 2 && side != 3) else (v == side || v == 2 && side != 3)
            @Composable
            fun Pin(m: Modifier, axis: Int, side: Int, horizontal: Boolean) {
                val active = on(axis, side)
                val c by animateColorAsState(if (active) colors.primary else colors.outline.copy(alpha = 0.6f), label = "pin")
                Box(m.clip(RoundedCornerShape(6.dp)).clickable {
                    app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
                    val cur = if (axis == 0) h else v
                    // Tapping the other side as well means "both"; tapping an active one leaves the other
                    val next = when {
                        side == 3 -> 3
                        cur == 2 -> 1 - side
                        cur == side -> side
                        cur == 0 || cur == 1 -> 2
                        else -> side
                    }
                    if (axis == 0) onH(next) else onV(next)
                }, contentAlignment = Alignment.Center) {
                    Box(Modifier.then(if (horizontal) Modifier.size(width = 16.dp, height = 3.dp) else Modifier.size(width = 3.dp, height = 16.dp)).clip(RoundedCornerShape(2.dp)).background(c))
                }
            }
            Pin(Modifier.align(Alignment.CenterStart).size(28.dp), 0, 0, true)
            Pin(Modifier.align(Alignment.CenterEnd).size(28.dp), 0, 1, true)
            Pin(Modifier.align(Alignment.TopCenter).size(28.dp), 1, 0, false)
            Pin(Modifier.align(Alignment.BottomCenter).size(28.dp), 1, 1, false)
            // The layer itself; tap to centre both ways
            val centred = h == 3 && v == 3
            Box(Modifier.align(Alignment.Center).size(30.dp).clip(RoundedCornerShape(8.dp))
                .background(if (centred) colors.primaryContainer else colors.surfaceContainerLow)
                .border(1.5.dp, if (centred) colors.primary else colors.outlineVariant, RoundedCornerShape(8.dp))
                .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); onH(3); onV(3) })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val hs = listOf(tr("Left", "Слева"), tr("Right", "Справа"), tr("Both", "Растянуть"), tr("Centre", "Центр"), tr("Scale", "Масштаб"))
            val vs = listOf(tr("Top", "Сверху"), tr("Bottom", "Снизу"), tr("Both", "Растянуть"), tr("Centre", "Центр"), tr("Scale", "Масштаб"))
            ConstraintMenu(Icons.Outlined.SwapHoriz, hs, h, onH)
            ConstraintMenu(Icons.Outlined.SwapVert, vs, v, onV)
        }
    }
}

@Composable
private fun ConstraintMenu(axis: androidx.compose.ui.graphics.vector.ImageVector, labels: List<String>, value: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        Row(
            Modifier.fillMaxWidth().height(40.dp).then(app.maket.ui.components.fieldContainer(open))
                .clickable { open = true }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(axis, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(labels.getOrElse(value) { labels[0] }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp)) {
            labels.forEachIndexed { i, l ->
                DropdownMenuItem(text = { Text(l) }, onClick = { open = false; onPick(i) },
                    trailingIcon = { if (i == value) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) })
            }
        }
    }
}

/**
 * Skew and perspective: sliders always work from the shapes as they were when you started,
 * so you can go back and forth freely; shapes become vectors (as in the Figma plugin).
 */
@Composable
private fun DistortBody(state: EditorState, sel: List<Node>) {
    // Three ways to bend a layer: live 3D (turn it in space, give it thickness), skew sliders, or corner points
    val canSkew = sel.none { it.libKey != null || it.type == NodeType.IMAGE }
    var mode by remember { mutableStateOf(0) }
    // Leaving the panel or the points mode puts the corner points away (they never linger on the canvas)
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { state.distort = null } }
    val ses = if (canSkew && mode > 0) state.distortSession() else null
    app.maket.ui.components.ConnectedToggle(
        if (canSkew) listOf("3D", tr("Skew", "Наклон"), tr("By points", "По точкам")) else listOf("3D"),
        if (canSkew) mode else 0,
        { k -> mode = k; if (k > 0) state.setDistortPoints(k == 2) else state.distort = null; Haptics.play(Haptic.TICK) },
        Modifier.padding(horizontal = H), height = 40.dp,
    )
    if (mode == 0 || !canSkew) { ThreeDBody(state, sel); return }
    ses ?: return
    fun change(f: (DistortSession) -> Unit) { f(ses); state.applyDistort(ses) }
    val points = mode == 2
    if (points) {
        Hint(tr("Drag the corners on the canvas anywhere — or a side's middle to move the whole side. They snap to other layers.", "Тяните углы на холсте куда угодно — или середину стороны, чтобы сдвинуть всю сторону. Точки липнут к другим слоям."))
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = { state.resetDistort() }) {
                Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Reset", "Сбросить"))
            }
        }
        return
    }
    run {
        SliderRow(tr("Horizontal", "По горизонтали"), ses.skewX, -60f..60f, "°") { v -> change { it.skewX = v } }
        SliderRow(tr("Vertical", "По вертикали"), ses.skewY, -60f..60f, "°") { v -> change { it.skewY = v } }
        Text(tr("Perspective", "Перспектива"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
        SliderRow(tr("Left – right", "Влево – вправо"), ses.perspH * 100f, -90f..90f, "%") { v -> change { it.perspH = v / 100f } }
        SliderRow(tr("Up – down", "Вверх – вниз"), ses.perspV * 100f, -90f..90f, "%") { v -> change { it.perspV = v / 100f } }
    }
    Text(tr("Isometric", "Изометрия"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
    val c30 = 0.8660254f
    val presets = listOf(
        tr("Left", "Слева") to floatArrayOf(c30, 0.5f, 0f, 1f),
        tr("Right", "Справа") to floatArrayOf(c30, -0.5f, 0f, 1f),
        tr("Top", "Сверху") to floatArrayOf(c30, 0.5f, -c30, 0.5f),
    )
    app.maket.ui.components.ConnectedToggle(
        presets.map { it.first }, presets.indexOfFirst { it.second.contentEquals(ses.preset) },
        { k -> change { it.preset = presets[k].second.copyOf(); it.skewX = 0f; it.skewY = 0f } },
        Modifier.padding(horizontal = H), height = 40.dp,
    )
    Hint(tr("Shapes and text become vectors. Pictures move but don’t bend.", "Фигуры и текст становятся векторами. Картинки сдвигаются, но не искажаются."))
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { state.resetDistort() }) {
            Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Reset", "Сбросить"))
        }
    }
}

/**
 * 3D, live: tilt the layer in space with a real camera, make it a solid with rounded edges, and light it. Presets for
 * the usual looks first (they show themselves), then every value on one line each.
 */
@Composable
private fun ThreeDBody(state: EditorState, sel: List<Node>) {
    val n = sel.first()
    val colors = MaterialTheme.colorScheme
    fun upd(key: String?, f: (Node) -> Node) = if (key != null) state.updateSelected(key, f) else state.updateSelected(f = f)
    data class P3(val label: String, val tx: Float, val ty: Float, val cam: Float, val depth: Float, val bevel: Float, val gloss: Float, val radius: Float = 6f, val glass: Boolean = false)
    // Sizes follow the layer, so a preset looks the same on a small icon and on a whole card
    val u = (min(n.w, n.h).takeIf { it > 0f } ?: 100f).coerceIn(16f, 400f) / 100f
    val presets = listOf(
        P3(tr("Flat", "Плоско"), 0f, 0f, 800f, 0f, 0f, 0f),
        P3(tr("Card", "Карточка"), 25f, -20f, 900f, 6f, 2f, 0f),
        P3(tr("Button", "Кнопка"), 22f, 0f, 900f, 18f, 7f, 0.4f),
        P3(tr("Puffy", "Пухлое"), 16f, 22f, 1000f, 56f, 28f, 0.8f, 28f),
        P3(tr("Glass", "Стекло"), 18f, 24f, 1000f, 44f, 22f, 0.3f, 24f, glass = true),
        P3(tr("Block", "Блок"), 28f, -32f, 1200f, 60f, 4f, 0f),
        P3(tr("Coin", "Монета"), 8f, 50f, 1000f, 14f, 3f, 0.7f),
        P3(tr("Isometric", "Изометрия"), 35f, -45f, 0f, 40f, 0f, 0f, 0f),
        P3(tr("Floor", "На полу"), 60f, 0f, 700f, 0f, 0f, 0f),
        P3(tr("Wall", "Стена"), 0f, 45f, 800f, 0f, 0f, 0f),
    )
    fun P3.on(node: Node): Node {
        val b = (bevel * u).roundToInt().toFloat()
        // Sharp corners would make a picture frame of a rounded solid: they get rounded with it (never the other way round)
        val sharp = node.cornerRadius <= 0f && node.cornerRadii.none { it > 0f } && node.type in listOf(NodeType.RECT, NodeType.FRAME, NodeType.IMAGE)
        var r = node.copy(tiltX = tx, tiltY = ty, camera = cam, depth = (depth * u).roundToInt().toFloat(), bevel = b, gloss = gloss, cornerRadius = if (sharp && b > 0f) b else node.cornerRadius)
        if (glass) {
            // Clear material: a hint of the colour stays, what is behind shows through and bends
            if (r.effects.none { it.type == EffectType.GLASS }) r = r.copy(effects = r.effects + Effect(EffectType.GLASS, blur = 2f, refraction = 90f, dispersion = 40f, light = 90f))
            r = r.copy(fills = r.fills.map { f -> if (f.type == FillType.SOLID && (f.color ushr 24) > 0x66) f.copy(color = (f.color and 0xFFFFFFL) or 0x2E000000L) else f })
        }
        return r
    }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 4)
    val cache = remember { ImageCache() }
    Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.forEachIndexed { i, p ->
            val want = p.on(n)
            val on = n.tiltX == want.tiltX && n.tiltY == want.tiltY && n.depth == want.depth && n.camera == want.camera && n.bevel == want.bevel && (!p.glass || n.effects.any { it.type == EffectType.GLASS && it.visible })
            Column(
                Modifier.width(72.dp).clip(RoundedCornerShape(14.dp)).background(if (on) colors.secondaryContainer else colors.surfaceContainerHighest)
                    .clickable { Haptics.play(Haptic.TICK); upd(null) { p.on(it) } }.padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(72.dp, 54.dp)) {
                    val k = density
                    val tile = Node("t3p$i", if (p.label == tr("Coin", "Монета")) NodeType.ELLIPSE else NodeType.RECT, "", null, 21f, 13f, 30f, 28f, cornerRadius = p.radius, fills = listOf(Fill(colors.primary.toArgbLong())),
                        tiltX = p.tx, tiltY = p.ty, camera = if (p.cam > 0f) p.cam / 3f else 0f, depth = p.depth * 0.3f, bevel = p.bevel * 0.3f, gloss = p.gloss, depthShade = 0.5f)
                    scale(k, k, Offset.Zero) {
                        // Glass needs something to look through
                        val all = if (!p.glass) listOf(tile) else listOf(
                            Node("t3g$i", NodeType.RECT, "", null, 12f, 24f, 48f, 9f, cornerRadius = 4.5f, fills = listOf(Fill(colors.tertiary.toArgbLong()))),
                            tile.copy(fills = listOf(Fill(0x40FFFFFF)), effects = listOf(Effect(EffectType.GLASS, blur = 0.5f, refraction = 90f, light = 100f))),
                        )
                        val t = mapOf<String?, List<Node>>(null to all)
                        drawNodes(all, t, RenderEnv(measurer, emptyMap(), cache, pixelScale = k, trackBackdrop = p.glass, background = if (on) colors.secondaryContainer else colors.surfaceContainerHighest))
                    }
                }
                Text(p.label, style = MaterialTheme.typography.labelSmall, color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    }
    if (n.has3d() && (n.tiltX != 0f || n.tiltY != 0f)) Hint(tr("Drag the round knob beside the layer to turn it", "Тяните кружок рядом со слоем, чтобы вращать его"))
    PropGroup(tr("Turn", "Поворот")) {
        CompactSlider(tr("Up – down", "Вверх – вниз"), n.tiltX, -180f..180f, "°", stops = listOf(-90f, -45f, 45f, 90f)) { v -> upd("t3-x") { it.copy(tiltX = v) } }
        CompactSlider(tr("Left – right", "Влево – вправо"), n.tiltY, -180f..180f, "°", stops = listOf(-90f, -45f, 45f, 90f)) { v -> upd("t3-y") { it.copy(tiltY = v) } }
        CompactSlider(tr("Around", "По кругу"), ((n.rotation + 540f) % 360f) - 180f, -180f..180f, "°", stops = listOf(-90f, -45f, 45f, 90f)) { v -> upd("t3-z") { it.copy(rotation = v) } }
        CompactSlider(tr("Perspective", "Перспектива"), if (n.camera <= 0f) 0f else ((3000f - n.camera).coerceIn(0f, 2800f) / 28f).roundToInt().toFloat(), 0f..100f, "%", default = 79f) { v ->
            upd("t3-cam") { it.copy(camera = if (v <= 0.5f) 0f else 3000f - v * 28f) }
        }
    }
    val maxBevel = max(1f, min(n.w, n.h) / 2f)
    PropGroup(tr("Solid", "Объём")) {
        CompactSlider(tr("Depth", "Толщина"), n.depth, 0f..200f, fieldMax = 2000f) { v -> upd("t3-d") { it.copy(depth = v) } }
        // Rounding needs thickness: pulling it on a flat layer gives it just enough
        CompactSlider(tr("Edges", "Грани"), n.bevel, 0f..maxBevel, fieldMax = 1000f) { v -> upd("t3-b") { it.copy(bevel = v, depth = if (it.depth < 1f && v > 0f) (v * 2f).roundToInt().toFloat() else it.depth) } }
        // The outline's own corners, right here: together with the edges they make the figure
        if (n.type in listOf(NodeType.RECT, NodeType.FRAME, NodeType.IMAGE, NodeType.POLYGON, NodeType.STAR) && n.cornerRadii.none { it >= 0f })
            CompactSlider(tr("Corners", "Углы"), n.cornerRadius, 0f..maxBevel, fieldMax = 1000f) { v -> upd("t3-r") { it.copy(cornerRadius = v) } }
    }
    if (n.depth > 0f) PropGroup(tr("Light and material", "Свет и материал")) {
        CompactSlider(tr("Shade", "Тень на боках"), n.depthShade * 100f, 0f..100f, "%", default = 35f) { v -> upd("t3-s") { it.copy(depthShade = v / 100f) } }
        CompactSlider(tr("Light from", "Откуда свет"), n.lightDir, -180f..180f, "°", default = -45f, stops = listOf(-90f, 0f, 45f, 90f)) { v -> upd("t3-l") { it.copy(lightDir = v) } }
        CompactSlider(tr("Gloss", "Глянец"), n.gloss * 100f, 0f..100f, "%") { v -> upd("t3-g") { it.copy(gloss = v / 100f) } }
        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Sides", "Бока"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            app.maket.ui.components.TonalChip(n.depthColor == 0L, { upd(null) { it.copy(depthColor = 0L) } }, label = { Text(tr("As the layer", "Как слой"), maxLines = 1, softWrap = false) })
            listOf(0xFF1D1B20, 0xFF79747E, 0xFFFFFFFF, 0xFF4F378B, 0xFFB3261E, 0xFF8B5000, 0xFF386A20, 0xFF0061A4).forEach { c ->
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(c.toColor())
                        .border(if (n.depthColor == c) 3.dp else 1.dp, if (n.depthColor == c) colors.primary else colors.outlineVariant, CircleShape)
                        .clickable { Haptics.play(Haptic.TICK); upd(null) { it.copy(depthColor = c) } },
                )
            }
            app.maket.ui.components.Tip(tr("Take from the canvas", "Взять с холста")) {
                IconButton(onClick = {
                    Haptics.play(Haptic.CLICK)
                    state.eyedropperRaw = false
                    state.eyedropper = { c -> state.updateSelected { it.copy(depthColor = (c and 0xFFFFFFL) or 0xFF000000L) } }
                }, modifier = Modifier.size(40.dp)) { Icon(Icons.Outlined.Colorize, tr("Eyedropper", "Пипетка"), Modifier.size(20.dp)) }
            }
        }
    }
    Hint(tr("Live 3D: the layer stays editable. Shadows, glass, blur, tints and blending work on the whole object.", "Живое 3D: слой остаётся редактируемым. Тени, стекло, размытие, перекраска и смешивание работают со всем объектом."))
    if (n.has3d()) Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { Haptics.play(Haptic.CLICK); upd(null) { it.copy(tiltX = 0f, tiltY = 0f, camera = 800f, depth = 0f, depthShade = 0.35f, depthColor = 0L, bevel = 0f, gloss = 0f, lightDir = -45f) } }) {
            Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Reset 3D", "Сбросить 3D"))
        }
    }
}

@Composable
private fun SelectionColorsBody(state: EditorState, onPick: (ColorTarget) -> Unit) {
    val list = state.selectionColors()
    if (list.isEmpty()) { Hint(tr("No solid colours here.", "Здесь нет однотонных цветов.")); return }
    Hint(tr("Change a colour once — every layer using it follows.", "Измените цвет один раз — поменяется во всех слоях."))
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = H), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.take(16).forEach { (c, count) ->
            Row(
                Modifier.fillMaxWidth().height(48.dp).openerRow(14.dp)
                    .clickable { onPick(ColorTarget.Replace(c)) }.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(c.toColor()).border(1.dp, colors.outlineVariant, RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(12.dp))
                Text("#" + c.toColor().toHex() + (((c ushr 24) and 0xFF).let { a -> if (a < 255) "  ${a * 100 / 255}%" else "" }), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(tr("$count", "$count"), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
            }
        }
    }
}

/** Figma's arc controls for ellipses: pies, rings, gauges and ring segments. */
@Composable
private fun ArcBody(state: EditorState, n: Node) {
    SliderRow(tr("Start", "Начало"), n.arcStart, 0f..360f, "°") { v -> state.updateSelected("arc-start") { it.copy(arcStart = v) } }
    SliderRow(tr("Sweep", "Дуга"), n.arcSweep / 3.6f, 0f..100f, "%") { v -> state.updateSelected("arc-sweep") { it.copy(arcSweep = v * 3.6f) } }
    SliderRow(tr("Ratio", "Отверстие"), n.arcRatio * 100f, 0f..95f, "%") { v -> state.updateSelected("arc-ratio") { it.copy(arcRatio = v / 100f) } }
    // Quick shapes people actually make with arcs
    val presets = listOf(
        Triple(tr("Circle", "Круг"), 360f, 0f), Triple(tr("Ring", "Кольцо"), 360f, 0.7f),
        Triple(tr("Half", "Половина"), 180f, 0f), Triple(tr("Gauge", "Шкала"), 270f, 0.8f),
    )
    ChipRow(presets.mapIndexed { i, p -> i.toFloat() to p.first }, presets.indexOfFirst { it.second == n.arcSweep && it.third == n.arcRatio }.toFloat()) { v ->
        val p = presets[v.toInt()]
        state.updateSelected { it.copy(arcSweep = p.second, arcRatio = p.third, arcStart = if (p.second == 270f) 135f else if (p.second == 180f) 180f else 0f) }
    }
}

/** The flip icon turned on its side, for "flip vertical". */
private val FlipVerticalIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    val src = Icons.Outlined.Flip
    androidx.compose.ui.graphics.vector.ImageVector.Builder("flipV", src.defaultWidth, src.defaultHeight, src.viewportWidth, src.viewportHeight).apply {
        addGroup(rotate = 90f, pivotX = src.viewportWidth / 2f, pivotY = src.viewportHeight / 2f)
        fun walk(g: androidx.compose.ui.graphics.vector.VectorGroup) {
            for (c in g) when (c) {
                is androidx.compose.ui.graphics.vector.VectorPath -> addPath(c.pathData, c.pathFillType, c.name, c.fill, c.fillAlpha, c.stroke, c.strokeAlpha, c.strokeLineWidth, c.strokeLineCap, c.strokeLineJoin, c.strokeLineMiter)
                is androidx.compose.ui.graphics.vector.VectorGroup -> walk(c)
            }
        }
        walk(src.root)
        clearGroup()
    }.build()
}

@Composable
private fun CornersBody(state: EditorState, n: Node) {
    val boxy = n.type == NodeType.RECT || n.type == NodeType.FRAME || n.type == NodeType.IMAGE
    val maxR = max(1f, min(n.w, n.h) / 2f).roundToInt().toFloat()
    val pointPath = n.isPointEditable()
    val independent = if (pointPath) n.points.any { it.r >= 0f } else n.cornerRadii.isNotEmpty()
    SliderRow(tr("Corner radius", "Радиус скругления"), min(n.cornerRadius, maxR), 0f..maxR, fieldRange = 0f..10000f) { v ->
        state.updateSelected("radius") { it.copy(cornerRadius = v, cornerRadii = emptyList(), points = it.points.map { p -> p.copy(r = -1f) }) }
    }
    ChipRow(listOf(0f, 4f, 8f, 12f, 16f, 28f, maxR).distinct().map { it to if (it == maxR && it > 28f) tr("Full", "Максимум") else fmt(it) }, n.cornerRadius) { v ->
        state.updateSelected { it.copy(cornerRadius = v, cornerRadii = emptyList(), points = it.points.map { p -> p.copy(r = -1f) }) }
    }
    // Figma's corner smoothing: shown once there is something to smooth; 60 % is the iOS curve and catches the finger
    if (n.cornerRadius > 0f || n.cornerRadii.any { it > 0f } || n.points.any { it.r > 0f }) {
        CompactSlider(tr("Smoothing", "Сглаживание"), n.cornerSmoothing * 100f, 0f..100f, "%", stops = listOf(60f)) { v -> state.updateSelected("smoothing") { it.copy(cornerSmoothing = v / 100f) } }
        if (n.cornerSmoothing in 0.595f..0.605f) Text(tr("The curve of iOS corners", "Как углы в iOS"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = H))
    }
    SwitchRow(tr("Each corner separately", "Каждый угол отдельно"), independent) { on ->
        state.updateSelected { nn ->
            if (!on) nn.copy(cornerRadii = emptyList(), points = nn.points.map { it.copy(r = -1f) })
            else if (nn.isPointEditable()) nn.copy(points = nn.points.map { it.copy(r = nn.cornerRadius) })
            else nn.copy(cornerRadii = List(nn.cornerVertices().size) { nn.cornerRadius })
        }
    }
    if (!independent) {
        Hint(tr("Works for any shape — even merged ones and pen drawings.", "Работает для любых фигур — и объединённых, и нарисованных пером."))
        return
    }
    fun radiusOf(i: Int): Float = if (pointPath) n.points.getOrNull(i)?.r?.takeIf { it >= 0f } ?: n.cornerRadius else n.radiusAt(i)
    fun setRadius(i: Int, v: Float) {
        state.cornerFocus = i
        state.updateSelected("corner$i") { nn ->
            if (nn.isPointEditable()) nn.copy(points = nn.points.mapIndexed { j, p -> if (j == i) p.copy(r = v) else p })
            else {
                val size = nn.cornerVertices().size
                val list = MutableList(size) { j -> nn.cornerRadii.getOrNull(j) ?: nn.cornerRadius }
                if (i in list.indices) list[i] = v
                nn.copy(cornerRadii = list)
            }
        }
    }
    if (boxy) {
        // Laid out like the corners themselves: top-left, top-right / bottom-left, bottom-right (model order TL, TR, BR, BL)
        listOf(listOf(0, 1), listOf(3, 2)).forEach { pair ->
            FieldRow {
                pair.forEach { i ->
                    NumberField(
                        "", radiusOf(i), { v -> setRadius(i, v) }, Modifier.weight(1f), min = 0f, max = 10000f,
                        leading = { CornerGlyph(i, active = state.cornerFocus == i) },
                        onFocus = { state.cornerFocus = i },
                    )
                }
            }
        }
        // One tap to make all four equal again, or the classic "pill on one side" shapes
        val r = radiusOf(0).coerceAtLeast(radiusOf(1)).coerceAtLeast(radiusOf(2)).coerceAtLeast(radiusOf(3)).takeIf { it > 0f } ?: 16f
        fun setAll(list: List<Float>) = state.updateSelected { it.copy(cornerRadii = list) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Presets", "Пресеты"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            app.maket.ui.components.ConnectedIcons(listOf(
                app.maket.ui.components.ConnectedIcon(CornerPresetIcon(listOf(1f, 1f, 1f, 1f)), tr("All equal", "Все одинаковые"), onClick = { setAll(listOf(r, r, r, r)) }),
                app.maket.ui.components.ConnectedIcon(CornerPresetIcon(listOf(1f, 1f, 0f, 0f)), tr("Top", "Сверху"), onClick = { setAll(listOf(r, r, 0f, 0f)) }),
                app.maket.ui.components.ConnectedIcon(CornerPresetIcon(listOf(0f, 0f, 1f, 1f)), tr("Bottom", "Снизу"), onClick = { setAll(listOf(0f, 0f, r, r)) }),
                app.maket.ui.components.ConnectedIcon(CornerPresetIcon(listOf(1f, 0f, 1f, 0f)), tr("Diagonal", "По диагонали"), onClick = { setAll(listOf(r, 0f, r, 0f)) }),
            ), height = 40.dp, fill = false, itemWidth = 44.dp)
        }
        return
    }
    val indices = n.sharpVertexIndices()
    Hint(tr("Numbers match the dots on the canvas.", "Номера совпадают с точками на холсте."))
    indices.chunked(2).forEachIndexed { row, pair ->
        FieldRow {
            pair.forEachIndexed { k, i ->
                NumberField("${row * 2 + k + 1}", radiusOf(i), { v -> setRadius(i, v) }, Modifier.weight(1f), min = 0f, max = 10000f, onFocus = { state.cornerFocus = i })
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** A corner drawn as a rounded quarter, pointing where it sits: 0 TL, 1 TR, 2 BR, 3 BL. */
@Composable
private fun CornerGlyph(corner: Int, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (active) colors.primary else colors.onSurfaceVariant, label = "cg")
    androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
        val s = size.minDimension
        val inset = s * 0.18f
        val len = s - inset * 2f
        val r = len * 0.6f
        val p = androidx.compose.ui.graphics.Path().apply {
            // Top-left corner, then rotated into place
            moveTo(inset, inset + len)
            lineTo(inset, inset + r)
            quadraticTo(inset, inset, inset + r, inset)
            lineTo(inset + len, inset)
        }
        rotate(90f * corner) {
            drawPath(p, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/** Tiny square showing which corners a preset rounds (TL, TR, BR, BL weights). */
private val cornerPresetCache = mutableMapOf<List<Float>, androidx.compose.ui.graphics.vector.ImageVector>()
private fun CornerPresetIcon(k: List<Float>): androidx.compose.ui.graphics.vector.ImageVector = cornerPresetCache.getOrPut(k) {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("corners", 24.dp, 24.dp, 24f, 24f).apply {
        val l = 5f; val t = 5f; val rr = 19f; val b = 19f
        fun rad(i: Int) = 7f * k[i]
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathBuilder().apply {
                moveTo(l + rad(0), t)
                lineTo(rr - rad(1), t)
                if (rad(1) > 0f) quadTo(rr, t, rr, t + rad(1))
                lineTo(rr, b - rad(2))
                if (rad(2) > 0f) quadTo(rr, b, rr - rad(2), b)
                lineTo(l + rad(3), b)
                if (rad(3) > 0f) quadTo(l, b, l, b - rad(3))
                lineTo(l, t + rad(0))
                if (rad(0) > 0f) quadTo(l, t, l + rad(0), t)
                close()
            }.nodes,
            fill = null,
            stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
            strokeLineWidth = 2f,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
    }.build()
}

@Composable
private fun ShapeBody(state: EditorState, n: Node) {
    if (n.type == NodeType.ELLIPSE) { ArcBody(state, n); return }
    val star = n.type == NodeType.STAR
    FieldRow {
        Text(if (star) tr("Points", "Лучи") else tr("Corners", "Углы"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { state.updateSelected { it.copy(sides = (it.sides - 1).coerceAtLeast(3), cornerRadii = emptyList()) } }, enabled = n.sides > 3) {
            Icon(Icons.Outlined.Remove, tr("Fewer", "Меньше"))
        }
        NumberField("", n.sides.toFloat(), { v -> state.updateSelected("sides") { it.copy(sides = v.roundToInt().coerceIn(3, 60), cornerRadii = emptyList()) } }, Modifier.width(80.dp), min = 3f, max = 60f)
        FilledTonalIconButton(onClick = { state.updateSelected { it.copy(sides = (it.sides + 1).coerceAtMost(60), cornerRadii = emptyList()) } }, enabled = n.sides < 60) {
            Icon(Icons.Outlined.Add, tr("More", "Больше"))
        }
    }
    ChipRow(listOf(3f, 4f, 5f, 6f, 8f, 12f).map { it to fmt(it) }, n.sides.toFloat()) { v -> state.updateSelected { it.copy(sides = v.roundToInt(), cornerRadii = emptyList()) } }
    if (star) {
        SliderRow(tr("Depth", "Глубина"), 100f - (n.innerRatio * 100f).roundToInt(), 0f..95f, "%") { v ->
            state.updateSelected("ratio") { it.copy(innerRatio = (100f - v) / 100f) }
        }
    }
    val maxR = max(1f, min(n.w, n.h) / 2f).roundToInt().toFloat()
    SliderRow(if (star) tr("Point rounding", "Скругление лучей") else tr("Corner rounding", "Скругление углов"), min(n.cornerRadius, maxR), 0f..maxR, fieldRange = 0f..10000f) { v ->
        state.updateSelected("srad") { it.copy(cornerRadius = v, cornerRadii = emptyList()) }
    }
    if (star) {
        val inner = if (n.innerCorner >= 0f) n.innerCorner else n.cornerRadius
        SliderRow(tr("Valley rounding", "Скругление впадин"), min(inner, maxR), 0f..maxR, fieldRange = 0f..10000f) { v ->
            state.updateSelected("irad") { it.copy(innerCorner = v, cornerRadii = emptyList()) }
        }
    }
    Hint(tr("Pick a ready Material 3 Expressive shape in Add → Shapes, then tune it here.", "Готовые фигуры Material 3 Expressive — в «Добавить → Фигуры»; здесь их можно донастроить."))
}

// ---------------------------------------------------------------- effects

private val ElevationPresets = listOf(
    Effect(EffectType.DROP_SHADOW, color = 0x26000000, x = 0f, y = 1f, blur = 3f),
    Effect(EffectType.DROP_SHADOW, color = 0x26000000, x = 0f, y = 2f, blur = 6f),
    Effect(EffectType.DROP_SHADOW, color = 0x26000000, x = 0f, y = 4f, blur = 8f),
    Effect(EffectType.DROP_SHADOW, color = 0x26000000, x = 0f, y = 6f, blur = 10f),
    Effect(EffectType.DROP_SHADOW, color = 0x26000000, x = 0f, y = 8f, blur = 12f),
)

fun EffectType.title(): String = when (this) {
    EffectType.DROP_SHADOW -> tr("Drop shadow", "Тень")
    EffectType.INNER_SHADOW -> tr("Inner shadow", "Внутренняя тень")
    EffectType.LAYER_BLUR -> tr("Layer blur", "Размытие слоя")
    EffectType.BACKGROUND_BLUR -> tr("Background blur", "Размытие фона")
    EffectType.NOISE -> tr("Noise", "Шум")
    EffectType.GLASS -> tr("Glass", "Стекло")
    EffectType.TINT -> tr("Colour overlay", "Перекраска")
    EffectType.LIGHT -> tr("Directional light", "Направленный свет")
    EffectType.FILTER -> tr("Filter", "Фильтр")
}

fun EffectType.shortTitle(): String = when (this) {
    EffectType.DROP_SHADOW -> tr("Shadow", "Тень")
    EffectType.INNER_SHADOW -> tr("Inner shadow", "Внутр. тень")
    EffectType.LAYER_BLUR -> tr("Blur", "Размытие")
    EffectType.BACKGROUND_BLUR -> tr("Backdrop", "Фон")
    EffectType.NOISE -> tr("Noise", "Шум")
    EffectType.GLASS -> tr("Glass", "Стекло")
    EffectType.TINT -> tr("Colour", "Цвет")
    EffectType.LIGHT -> tr("Light", "Свет")
    EffectType.FILTER -> tr("Filter", "Фильтр")
}

fun EffectType.icon(): ImageVector = when (this) {
    EffectType.DROP_SHADOW -> MaketIcons.FxDropShadow
    EffectType.INNER_SHADOW -> MaketIcons.FxInnerShadow
    EffectType.LAYER_BLUR -> MaketIcons.FxLayerBlur
    EffectType.BACKGROUND_BLUR -> MaketIcons.FxBackgroundBlur
    EffectType.NOISE -> MaketIcons.FxNoise
    EffectType.GLASS -> MaketIcons.FxGlass
    EffectType.TINT -> MaketIcons.FxTint
    EffectType.LIGHT -> MaketIcons.FxLight
    EffectType.FILTER -> MaketIcons.FxTint
}

private fun EffectType.defaultEffect(): Effect = when (this) {
    EffectType.DROP_SHADOW -> ElevationPresets[2]
    EffectType.INNER_SHADOW -> Effect(EffectType.INNER_SHADOW, color = 0x40000000, x = 0f, y = 2f, blur = 6f)
    EffectType.LAYER_BLUR -> Effect(EffectType.LAYER_BLUR, blur = 8f)
    EffectType.BACKGROUND_BLUR -> Effect(EffectType.BACKGROUND_BLUR, blur = 16f)
    EffectType.NOISE -> Effect(EffectType.NOISE, color = 0x40000000, size = 1f, density = 0.5f)
    EffectType.GLASS -> Effect(EffectType.GLASS, blur = 4f)
    EffectType.TINT -> Effect(EffectType.TINT, color = 0xFF6750A4, color2 = 0x00000000, light = 100f, angle = 90f, mode = 0)
    EffectType.LIGHT -> Effect(EffectType.LIGHT, color = 0xFFFFF4E0, color2 = 0xFF000000, light = 60f, angle = -45f, spread = 70f, mode = 0)
    EffectType.FILTER -> Effect(EffectType.FILTER, color = 0xFF2A1B6B, color2 = 0xFFFFC2A8, light = 70f, mode = 0)
}

private fun EffectType.allowedFor(n: Node): Boolean = when (this) {
    EffectType.INNER_SHADOW, EffectType.NOISE, EffectType.BACKGROUND_BLUR -> n.type != NodeType.TEXT && n.type != NodeType.GROUP && n.type != NodeType.LINE
    EffectType.DROP_SHADOW -> n.type != NodeType.GROUP
    EffectType.LAYER_BLUR -> true
    EffectType.GLASS -> n.type != NodeType.GROUP && n.type != NodeType.LINE
    EffectType.TINT, EffectType.LIGHT, EffectType.FILTER -> true
}

private fun Effect.summary(): String = when (type) {
    EffectType.DROP_SHADOW, EffectType.INNER_SHADOW -> "${fmt(x)}, ${fmt(y)} · ${fmt(blur)}" + if (spread != 0f) " · ${fmt(spread)}" else ""
    EffectType.LAYER_BLUR, EffectType.BACKGROUND_BLUR -> fmt(blur)
    EffectType.NOISE -> "${fmt(size)} · ${(density * 100).roundToInt()}%"
    EffectType.GLASS -> tr("Refraction", "Преломление") + " ${refraction.roundToInt()} · " + tr("depth", "глубина") + " ${fmt(depth)}"
    EffectType.TINT -> (if ((color2 ushr 24) == 0L) tr("Solid", "Цвет") else tr("Gradient", "Градиент")) + " · ${light.roundToInt()}%"
    EffectType.LIGHT -> "${angle.roundToInt()}° · ${light.roundToInt()}%"
    EffectType.FILTER -> (FilterNames.getOrNull(mode)?.invoke() ?: "") + " · ${light.roundToInt()}%"
}

val FilterNames: List<() -> String> = listOf(
    { tr("Vignette", "Виньетка") }, { tr("Brighten", "Светлее") }, { tr("Darken", "Темнее") }, { tr("Warm", "Тёплый") }, { tr("Cool", "Холодный") },
    { tr("Matte", "Матовый") }, { tr("Gloss", "Глянец") }, { tr("Scanlines", "Развёртка") }, { tr("Duotone", "Дуотон") }, { tr("Vintage", "Винтаж") },
    { tr("Contrast", "Контраст") }, { tr("Night", "Ночь") }, { tr("Dream", "Мечта") }, { tr("Stripes", "Полосы") },
)

/** Figma-style effect stack: add any number of shadows, blurs and noise, each in its own collapsible card. */
@Composable
private fun EffectsBody(state: EditorState, n: Node, pick: (ColorTarget) -> Unit) {
    val list = n.allEffects()
    var open by remember(n.id) { mutableStateOf(if (list.isEmpty()) -1 else list.lastIndex) }
    fun update(key: String?, f: (List<Effect>) -> List<Effect>) {
        val upd: (Node) -> Node = { nn -> nn.copy(shadow = null, effects = f(nn.allEffects())) }
        if (key != null) state.updateSelected(key, upd) else state.updateSelected(f = upd)
    }
    // Ready-made looks first: the quickest way to a good result
    var libraryOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().propStart().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Ready-made", "Готовые эффекты"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        TextButton(onClick = { libraryOpen = true }) { Text(tr("All ${EffectPresets.size}", "Все ${EffectPresets.size}")) }
    }
    val quick = remember { listOf("liquid-glass", "lvl2", "soft", "floating", "frosted", "glow-primary", "neon-pink", "pressed", "grain", "soft-focus").mapNotNull { k -> EffectPresets.firstOrNull { it.key == k } } }
    Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val applied = n.appliedPresets()
        quick.forEach { pr -> EffectPresetTile(pr, pr.key in applied, Modifier.width(92.dp)) { state.toggleEffectPreset(pr) } }
    }
    n.appliedPresets().takeIf { it.isNotEmpty() }?.let { AppliedLooksBar(state, it, Modifier.padding(horizontal = 16.dp)) }
    if (libraryOpen) EffectLibrarySheet(state) { libraryOpen = false }
    GroupLabel(tr("Add effect", "Добавить эффект"))
    // Compact M3 chips that wrap onto as many lines as they need — the whole name, an 18 dp icon, nothing cut
    val types = EffectType.entries.filter { it.allowedFor(n) && it != EffectType.TINT }
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = H),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        types.forEach { t ->
            app.maket.ui.components.TonalChip(
                selected = false,
                onClick = { Haptics.play(Haptic.CLICK); update(null) { it + t.defaultEffect() }; open = list.size },
                label = { Text(t.shortTitle(), maxLines = 1, softWrap = false) },
                leadingIcon = { Icon(t.icon(), null, Modifier.size(18.dp)) },
            )
        }
    }
    if (list.isEmpty()) {
        Hint(tr("Effects stack on top of each other, like in Figma. Tap one above to add it.", "Эффекты складываются друг с другом, как в Figma. Нажмите на любой выше, чтобы добавить."))
        StylesShortcut(state)
        return
    }
    list.forEachIndexed { i, e ->
        // Colour overlays live in Fill → Recolour
        if (e.type == EffectType.TINT) return@forEachIndexed
        val expanded = open == i
        val colors = MaterialTheme.colorScheme
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (expanded) colors.surfaceContainerHigh else colors.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).animateContentSize(Motion.smooth()),
        ) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { open = if (expanded) -1 else i }
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(if (e.visible) colors.secondaryContainer else colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Icon(e.type.icon(), null, Modifier.size(20.dp), tint = if (e.visible) colors.onSecondaryContainer else colors.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.type.title(), style = MaterialTheme.typography.titleSmall, color = if (e.visible) colors.onSurface else colors.onSurfaceVariant)
                        Text(e.summary(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    IconButton(onClick = { update(null) { l -> l.mapIndexed { j, x -> if (j == i) x.copy(visible = !x.visible) else x } } }, modifier = Modifier.size(48.dp)) {
                        Icon(if (e.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, tr("Show / hide", "Показать / скрыть"), Modifier.size(20.dp))
                    }
                    IconButton(onClick = { update(null) { l -> l.filterIndexed { j, _ -> j != i } }; if (open == i) open = -1 }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, tr("Remove", "Убрать"), Modifier.size(20.dp))
                    }
                    val rot by androidx.compose.animation.core.animateFloatAsState(if (expanded) 180f else 0f, Motion.smooth(), label = "chev")
                    Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.padding(end = 8.dp).size(20.dp).graphicsLayer { rotationZ = rot }, tint = colors.onSurfaceVariant)
                }
                if (expanded) {
                    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EffectEditor(state, e, i, { key, f -> update(key) { l -> l.mapIndexed { j, x -> if (j == i) f(x) else x } } }, pick)
                    }
                }
            }
        }
    }
    StylesShortcut(state)
}

@Composable
private fun EffectEditor(state: EditorState, e: Effect, i: Int, upd: (String?, (Effect) -> Effect) -> Unit, pick: (ColorTarget) -> Unit) {
    when (e.type) {
        EffectType.DROP_SHADOW, EffectType.INNER_SHADOW -> {
            if (e.type == EffectType.DROP_SHADOW) {
                Text(tr("Material elevation", "Уровни Material"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
                ChipRow(ElevationPresets.mapIndexed { k, p -> p to tr("Level ${k + 1}", "Уровень ${k + 1}") }, ElevationPresets.firstOrNull { it.y == e.y && it.blur == e.blur && it.x == e.x }) { p ->
                    upd(null) { it.copy(x = p.x, y = p.y, blur = p.blur, spread = 0f) }
                }
            }
            FieldRow {
                NumberField("X", e.x, { v -> upd("fx$i-x") { it.copy(x = v) } }, Modifier.weight(1f))
                NumberField("Y", e.y, { v -> upd("fx$i-y") { it.copy(y = v) } }, Modifier.weight(1f))
            }
            FieldRow {
                NumberField(tr("Blur", "Размытие"), e.blur, { v -> upd("fx$i-b") { it.copy(blur = v) } }, Modifier.weight(1f), min = 0f)
                NumberField(tr("Spread", "Растяжение"), e.spread, { v -> upd("fx$i-s") { it.copy(spread = v) } }, Modifier.weight(1f))
            }
            PaintEditor(
                state, e.color, e.visible, "fx$i",
                onColor = { c, key -> upd(key) { it.copy(color = c) } },
                onToggle = {}, onRemove = {},
                onCustom = { pick(ColorTarget.EffectColor(i)) },
                controls = false,
            )
        }
        EffectType.LAYER_BLUR, EffectType.BACKGROUND_BLUR -> {
            SliderRow(tr("Blur", "Размытие"), e.blur, 0f..100f, fieldRange = 0f..1000f) { v -> upd("fx$i-b") { it.copy(blur = v) } }
            Hint(
                if (e.type == EffectType.LAYER_BLUR) tr("Blurs the whole layer, including its contents.", "Размывает весь слой вместе с содержимым.")
                else tr("Frosts what is behind the layer. Lower the fill opacity to see through it.", "Матовое стекло: размывает всё, что под слоем. Уменьшите прозрачность заливки, чтобы видеть сквозь него.")
            )
            SwitchRow(tr("Progressive", "Прогрессивное"), e.progressive) { on -> upd(null) { it.copy(progressive = on) } }
            if (e.progressive) {
                ChipRow(
                    listOf(0 to tr("Top", "Сверху"), 1 to tr("Bottom", "Снизу"), 2 to tr("Left", "Слева"), 3 to tr("Right", "Справа")), e.progDir,
                ) { d -> upd(null) { it.copy(progDir = d) } }
                SliderRow(tr("Full blur to", "Полное размытие до"), e.progEnd, 0f..100f, "%") { v -> upd("fx$i-pe") { it.copy(progEnd = v.coerceAtMost(it.progStart)) } }
                SliderRow(tr("Clear from", "Чётко начиная с"), e.progStart, 0f..100f, "%") { v -> upd("fx$i-ps") { it.copy(progStart = v.coerceAtLeast(it.progEnd)) } }
            }
            if (e.type == EffectType.BACKGROUND_BLUR) {
                Row(Modifier.padding(horizontal = 8.dp)) {
                    TextButton(onClick = {
                        state.updateSelected { nn -> nn.copy(fills = nn.fills.map { f -> if (alphaPercent(f.color) > 60f) f.copy(color = withAlpha(f.color, 40f)) else f }) }
                    }) { Text(tr("Make the fill see-through", "Сделать заливку полупрозрачной")) }
                }
            }
        }
        EffectType.GLASS -> GlassEditor(state, e, i, upd)
        EffectType.TINT -> {}
        EffectType.FILTER -> {
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterNames.forEachIndexed { k, name ->
                    app.maket.ui.components.TonalChip(k == e.mode, { Haptics.play(Haptic.TICK); upd(null) { it.copy(mode = k) } }, label = { Text(name(), maxLines = 1, softWrap = false) })
                }
            }
            SliderRow(tr("Strength", "Сила"), e.light, 0f..100f, "%") { v -> upd("fx$i-li") { it.copy(light = v.roundToInt().toFloat()) } }
            if (e.mode == Filters.DUOTONE) {
                GroupLabel(tr("Shadows", "Тени"))
                PaintEditor(state, e.color, e.visible, "fx$i", onColor = { c, key -> upd(key) { it.copy(color = c) } }, onToggle = {}, onRemove = {}, onCustom = { pick(ColorTarget.EffectColor(i)) }, controls = false)
                GroupLabel(tr("Highlights", "Света"))
                PaintEditor(state, e.color2, e.visible, "fx$i-2", onColor = { c, key -> upd(key) { it.copy(color2 = c or 0xFF000000L) } }, onToggle = {}, onRemove = {}, onCustom = { pick(ColorTarget.EffectColor2(i)) }, controls = false)
            }
        }
        EffectType.LIGHT -> {
            ChipRow(listOf(0 to tr("Soft", "Мягкий"), 1 to tr("Hard", "Жёсткий"), 2 to tr("Glow", "Свечение")), e.mode) { m -> upd(null) { it.copy(mode = m) } }
            SliderRow(tr("Direction", "Направление"), e.angle, -180f..180f, "°") { v -> upd("fx$i-ang") { it.copy(angle = v.roundToInt().toFloat()) } }
            SliderRow(tr("Intensity", "Яркость"), e.light, 0f..100f, "%") { v -> upd("fx$i-li") { it.copy(light = v.roundToInt().toFloat()) } }
            SliderRow(tr("Softness", "Мягкость"), e.spread, 0f..100f, "%") { v -> upd("fx$i-sp") { it.copy(spread = v.roundToInt().toFloat()) } }
            GroupLabel(tr("Light colour", "Цвет света"))
            PaintEditor(state, e.color, e.visible, "fx$i", onColor = { c, key -> upd(key) { it.copy(color = c) } }, onToggle = {}, onRemove = {}, onCustom = { pick(ColorTarget.EffectColor(i)) }, controls = false)
        }
        EffectType.NOISE -> {
            SliderRow(tr("Grain size", "Размер зерна"), e.size, 0.5f..8f, fieldRange = 0.5f..16f) { v -> upd("fx$i-size") { it.copy(size = (v * 2).roundToInt() / 2f) } }
            SliderRow(tr("Density", "Плотность"), (e.density * 100f).roundToInt().toFloat(), 0f..100f, "%") { v -> upd("fx$i-d") { it.copy(density = v / 100f) } }
            ChipRow(listOf(0xFF000000 to tr("Dark", "Тёмный"), 0xFFFFFFFF to tr("Light", "Светлый")), (e.color or 0xFF000000L).takeIf { it == 0xFF000000 || it == 0xFFFFFFFF }) { c ->
                upd(null) { it.copy(color = (c and 0x00FFFFFF) or (it.color and 0xFF000000)) }
            }
            PaintEditor(
                state, e.color, e.visible, "fx$i",
                onColor = { c, key -> upd(key) { it.copy(color = c) } },
                onToggle = {}, onRemove = {},
                onCustom = { pick(ColorTarget.EffectColor(i)) },
                controls = false,
            )
        }
    }
}

private val GlassLooks = listOf(
    Effect(EffectType.GLASS, blur = 4f),
    Effect(EffectType.GLASS, blur = 0f, refraction = 100f, depth = 24f, dispersion = 60f),
    Effect(EffectType.GLASS, blur = 16f, refraction = 60f, depth = 16f, dispersion = 30f),
    Effect(EffectType.GLASS, blur = 0f, refraction = 100f, depth = 24f, dispersion = 40f, splay = 100f),
)

/** Figma's Glass panel: light, refraction, depth, dispersion, frost and splay. */
@Composable
private fun GlassEditor(state: EditorState, e: Effect, i: Int, upd: (String?, (Effect) -> Effect) -> Unit) {
    val names = listOf(tr("Default", "Обычное"), tr("Clear", "Прозрачное"), tr("Frosted", "Матовое"), tr("Lens", "Линза"))
    ChipRow(GlassLooks.mapIndexed { k, g -> g to names[k] }, GlassLooks.firstOrNull { g ->
        g.blur == e.blur && g.refraction == e.refraction && g.depth == e.depth && g.dispersion == e.dispersion && g.splay == e.splay
    }) { g ->
        upd(null) { it.copy(blur = g.blur, refraction = g.refraction, depth = g.depth, dispersion = g.dispersion, splay = g.splay) }
    }
    GroupLabel(tr("Light", "Свет"))
    SliderRow(tr("Angle", "Угол"), e.angle, -180f..180f, "°") { v -> upd("fx$i-ang") { it.copy(angle = v.roundToInt().toFloat()) } }
    SliderRow(tr("Intensity", "Яркость"), e.light, 0f..100f, "%") { v -> upd("fx$i-li") { it.copy(light = v.roundToInt().toFloat()) } }
    // The rim's highlight: the bright line (Figma's "Highlight"), how thick it is, and the soft glow under it
    SliderRow(tr("Rim width", "Толщина обводки"), e.rimWidth, 0.25f..8f, " px") { v -> upd("fx$i-rw") { it.copy(rimWidth = (v * 4f).roundToInt() / 4f) } }
    SliderRow(tr("Glow", "Свечение"), e.glow, 0f..200f, "%") { v -> upd("fx$i-gl") { it.copy(glow = v.roundToInt().toFloat()) } }
    GroupLabel(tr("Glass", "Стекло"))
    SliderRow(tr("Refraction", "Преломление"), e.refraction, 0f..100f) { v -> upd("fx$i-rf") { it.copy(refraction = v.roundToInt().toFloat()) } }
    SliderRow(tr("Depth", "Глубина"), e.depth, 1f..100f, fieldRange = 1f..1000f) { v -> upd("fx$i-dp") { it.copy(depth = v.roundToInt().toFloat()) } }
    SliderRow(tr("Dispersion", "Дисперсия"), e.dispersion, 0f..100f) { v -> upd("fx$i-ds") { it.copy(dispersion = v.roundToInt().toFloat()) } }
    SliderRow(tr("Frost", "Матовость"), e.blur, 0f..100f, fieldRange = 0f..1000f) { v -> upd("fx$i-b") { it.copy(blur = v) } }
    SliderRow(tr("Splay", "Растекание"), e.splay, 0f..100f) { v -> upd("fx$i-sp") { it.copy(splay = v.roundToInt().toFloat()) } }
    Hint(tr(
        "Bends and frosts what is behind the layer; works on any shape and on text. Fills and strokes sit on top — keep the fill see-through.",
        "Преломляет и размывает то, что под слоем; работает с любой фигурой и с текстом. Заливка и обводка рисуются поверх — делайте заливку полупрозрачной.",
    ))
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = {
            state.updateSelected { nn -> nn.copy(fills = nn.fills.map { f -> if (alphaPercent(f.color) > 30f) f.copy(color = withAlpha(f.color, 10f)) else f }) }
        }) { Text(tr("Make the fill see-through", "Сделать заливку полупрозрачной")) }
    }
}

@Composable
private fun BlendPicker(state: EditorState, n: Node) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.padding(horizontal = H)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .then(app.maket.ui.components.fieldContainer(open))
                .clickable { open = true }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("Blend mode", "Режим наложения"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(n.blend.title(), style = MaterialTheme.typography.bodyLarge)
            }
            Icon(Icons.Outlined.KeyboardArrowDown, null, tint = colors.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            BlendGroups.forEachIndexed { gi, group ->
                if (gi > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                group.forEach { m ->
                    DropdownMenuItem(
                        text = { Text(m.title()) },
                        leadingIcon = { if (m == n.blend) Icon(Icons.Outlined.Check, null) else Spacer(Modifier.size(24.dp)) },
                        onClick = { open = false; state.updateSelected { it.copy(blend = m) } },
                    )
                }
            }
        }
    }
}

private val BlendGroups = listOf(
    listOf(LayerBlend.NORMAL),
    listOf(LayerBlend.DARKEN, LayerBlend.MULTIPLY, LayerBlend.COLOR_BURN),
    listOf(LayerBlend.LIGHTEN, LayerBlend.SCREEN, LayerBlend.COLOR_DODGE),
    listOf(LayerBlend.OVERLAY, LayerBlend.SOFT_LIGHT, LayerBlend.HARD_LIGHT),
    listOf(LayerBlend.DIFFERENCE, LayerBlend.EXCLUSION),
    listOf(LayerBlend.HUE, LayerBlend.SATURATION, LayerBlend.COLOR, LayerBlend.LUMINOSITY),
)

fun LayerBlend.title(): String = when (this) {
    LayerBlend.NORMAL -> tr("Normal", "Обычный")
    LayerBlend.DARKEN -> tr("Darken", "Затемнение")
    LayerBlend.MULTIPLY -> tr("Multiply", "Умножение")
    LayerBlend.COLOR_BURN -> tr("Color burn", "Затемнение основы")
    LayerBlend.LIGHTEN -> tr("Lighten", "Замена светлым")
    LayerBlend.SCREEN -> tr("Screen", "Экран")
    LayerBlend.COLOR_DODGE -> tr("Color dodge", "Осветление основы")
    LayerBlend.OVERLAY -> tr("Overlay", "Перекрытие")
    LayerBlend.SOFT_LIGHT -> tr("Soft light", "Мягкий свет")
    LayerBlend.HARD_LIGHT -> tr("Hard light", "Жёсткий свет")
    LayerBlend.DIFFERENCE -> tr("Difference", "Разница")
    LayerBlend.EXCLUSION -> tr("Exclusion", "Исключение")
    LayerBlend.HUE -> tr("Hue", "Цветовой тон")
    LayerBlend.SATURATION -> tr("Saturation", "Насыщенность")
    LayerBlend.COLOR -> tr("Color", "Цветность")
    LayerBlend.LUMINOSITY -> tr("Luminosity", "Яркость")
}

// ---------------------------------------------------------------- auto layout

@Composable
private fun AutoLayoutBody(state: EditorState, n: Node, count: Int) {
    val lay = n.layout?.takeIf { it.direction != LayoutDirection.NONE }
    val parentLay = n.parentId?.let { state.nodeMap[it] }?.layout?.takeIf { it.direction != LayoutDirection.NONE }
    // Figma's resizing, one row per side: Hug (fits its content) · Fixed · Fill (takes the room its auto layout frame gives)
    if (count == 1 && (lay != null || (parentLay != null && !n.absolute))) {
        GroupLabel(tr("Resizing", "Размер"))
        val canHug = lay != null || n.type == NodeType.TEXT
        fun options(): List<Pair<Int, String>> = buildList {
            if (canHug) add(0 to tr("Hug", "По содерж."))
            add(1 to tr("Fixed", "Фикс."))
            if (parentLay != null && !n.absolute) add(2 to tr("Fill", "Заполнить"))
        }
        fun current(w: Boolean): Int = when {
            (if (w) n.fillW else n.fillH) && parentLay != null -> 2
            lay != null && (if (w) lay.hugsW else lay.hugsH) -> 0
            n.type == NodeType.TEXT && w && n.autoWidth -> 0
            n.type == NodeType.TEXT && !w -> 0
            else -> 1
        }
        fun set(w: Boolean, k: Int) = state.updateSelected(if (w) "size-w" else "size-h") { x ->
            var r = if (w) x.copy(fillW = k == 2) else x.copy(fillH = k == 2)
            val l = r.layout?.takeIf { it.direction != LayoutDirection.NONE }
            if (l != null) r = r.copy(layout = if (w) l.copy(hugW = k == 0, hugH = l.hugsH) else l.copy(hugH = k == 0, hugW = l.hugsW))
            if (r.type == NodeType.TEXT && w) r = r.copy(autoWidth = k == 0)
            r
        }
        val sides = listOf(true, false).map { w -> w to options().let { o -> if (!w && n.type == NodeType.TEXT) o.filter { it.first != 1 || lay != null } else o } }
        @Composable
        fun side(w: Boolean, opts: List<Pair<Int, String>>, modifier: Modifier) = SizingChoice(
            if (w) tr("Width", "Ширина") else tr("Height", "Высота"), opts.indexOfFirst { it.first == current(w) }.coerceAtLeast(0), opts.map { it.second }, modifier,
        ) { k -> set(w, opts[k].first) }
        // Three words need the whole width of the panel, two fit in half of it
        if (sides.any { it.second.size > 2 }) sides.forEach { (w, opts) -> side(w, opts, Modifier.fillMaxWidth().padding(horizontal = H, vertical = 4.dp)) }
        else FieldRow { sides.forEach { (w, opts) -> side(w, opts, Modifier.weight(1f)) } }
    }
    if (count == 1 && parentLay != null) {
        SwitchRow(tr("Ignore auto layout (absolute position)", "Игнорировать автолэйаут (абсолютная позиция)"), n.absolute) { v ->
            state.updateSelected("absolute") { it.copy(absolute = v, fillW = if (v) false else it.fillW, fillH = if (v) false else it.fillH) }
        }
    }
    if (n.type != NodeType.FRAME || count > 1 || lay == null) {
        Hint(
            tr(
                "Auto layout stacks layers in a row or column with even spacing — like a real app layout.",
                "Автолэйаут выстраивает слои в ряд или колонку с равными отступами — как в настоящем приложении.",
            )
        )
        AddButton(tr("Add auto layout", "Добавить автолэйаут")) { state.addAutoLayout() }
        return
    }
    fun upd(key: String, f: (AutoLayout) -> AutoLayout) = state.updateSelected(key) { it.copy(layout = f(it.layout ?: AutoLayout())) }
    GroupLabel(tr("Direction", "Направление"))
    app.maket.ui.components.ConnectedToggle(
        listOf(tr("Vertical", "Колонка"), tr("Horizontal", "Ряд")),
        if (lay.direction == LayoutDirection.VERTICAL) 0 else 1,
        { k -> upd("dir") { it.copy(direction = if (k == 0) LayoutDirection.VERTICAL else LayoutDirection.HORIZONTAL) } },
        Modifier.padding(horizontal = H), icons = listOf(Icons.Outlined.ArrowDownward, Icons.AutoMirrored.Outlined.ArrowForward), height = 40.dp,
    )
    // Figma's alignment box: 3 × 3 spots; a tap sets where the children sit on both axes at once
    GroupLabel(tr("Alignment", "Выравнивание"))
    Row(Modifier.padding(horizontal = H), verticalAlignment = Alignment.CenterVertically) {
        AlignmentBox(lay) { main, cross -> upd("align9") { it.copy(justify = main, align = cross) } }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            app.maket.ui.components.ConnectedToggle(
                listOf(tr("Packed", "Вместе"), tr("Space between", "Поровну")), if (lay.spaceBetween) 1 else 0,
                { k -> upd("between") { it.copy(spaceBetween = k == 1) } }, height = 36.dp,
            )
            if (!lay.spaceBetween) NumberField(tr("Gap", "Промежуток"), lay.gap, { v -> upd("gap") { it.copy(gap = v) } }, Modifier.fillMaxWidth())
            else Text(tr("Gap: auto", "Промежуток: авто"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (lay.direction == LayoutDirection.HORIZONTAL && !lay.hugsW) {
        SwitchRow(tr("Wrap to the next line", "Переносить на новую строку"), lay.wrap) { v -> upd("wrap") { it.copy(wrap = v) } }
        if (lay.wrap) FieldRow { NumberField(tr("Between lines", "Между строками"), lay.crossGap ?: lay.gap, { v -> upd("crossGap") { it.copy(crossGap = v) } }, Modifier.weight(1f)) }
    }
    GroupLabel(tr("Padding", "Внутренние отступы"))
    val sides = lay.paddingR != null || lay.paddingB != null
    if (!sides) FieldRow {
        NumberField(tr("Left & right", "Слева и справа"), lay.paddingH, { v -> upd("padH") { it.copy(paddingH = v) } }, Modifier.weight(1f), min = 0f)
        NumberField(tr("Top & bottom", "Сверху и снизу"), lay.paddingV, { v -> upd("padV") { it.copy(paddingV = v) } }, Modifier.weight(1f), min = 0f)
    } else {
        FieldRow {
            NumberField(tr("Left", "Слева"), lay.paddingH, { v -> upd("padL") { it.copy(paddingH = v, paddingR = it.padX - it.paddingH) } }, Modifier.weight(1f), min = 0f)
            NumberField(tr("Right", "Справа"), lay.padX - lay.paddingH, { v -> upd("padR") { it.copy(paddingR = v) } }, Modifier.weight(1f), min = 0f)
        }
        FieldRow {
            NumberField(tr("Top", "Сверху"), lay.paddingV, { v -> upd("padT") { it.copy(paddingV = v, paddingB = it.padY - it.paddingV) } }, Modifier.weight(1f), min = 0f)
            NumberField(tr("Bottom", "Снизу"), lay.padY - lay.paddingV, { v -> upd("padB") { it.copy(paddingB = v) } }, Modifier.weight(1f), min = 0f)
        }
    }
    SwitchRow(tr("Each side separately", "Каждая сторона отдельно"), sides) { v ->
        upd("padSides") { if (v) it.copy(paddingR = it.paddingH, paddingB = it.paddingV) else it.copy(paddingR = null, paddingB = null) }
    }
    SwitchRow(tr("Clip content", "Обрезать содержимое"), n.clip) { v -> state.updateSelected("clip") { it.copy(clip = v) } }
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { state.setAutoLayout(false) }) { Text(tr("Remove auto layout", "Убрать автолэйаут")) }
    }
}

/**
 * Figma's alignment box: nine spots; the chosen one is a bar along the stacking direction. With "Space between"
 * the main axis is spread, so only the cross position is chosen (the whole line lights up).
 */
@Composable
private fun AlignmentBox(lay: AutoLayout, onPick: (main: LayoutAlign, cross: LayoutAlign) -> Unit) {
    val c = MaterialTheme.colorScheme
    val vertical = lay.direction == LayoutDirection.VERTICAL
    val aligns = listOf(LayoutAlign.START, LayoutAlign.CENTER, LayoutAlign.END)
    Column(
        Modifier.size(104.dp).clip(MaterialTheme.shapes.medium).background(c.surfaceContainerHighest).padding(6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        aligns.forEach { rowA ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                aligns.forEach { colA ->
                    val main = if (vertical) rowA else colA
                    val cross = if (vertical) colA else rowA
                    val on = cross == lay.align && (lay.spaceBetween || main == lay.justify)
                    Box(
                        Modifier.size(28.dp).clip(MaterialTheme.shapes.small).clickable { Haptics.play(Haptic.TICK); onPick(main, cross) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Box(Modifier.size(if (vertical) 16.dp else 6.dp, if (vertical) 6.dp else 16.dp).clip(CircleShape).background(c.primary))
                        else Box(Modifier.size(4.dp).clip(CircleShape).background(c.onSurfaceVariant.copy(alpha = 0.5f)))
                    }
                }
            }
        }
    }
}

/** A small labelled two-way choice (Fixed / Fill, Hug / Fixed). */
@Composable
private fun SizingChoice(label: String, selected: Int, options: List<String>, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        app.maket.ui.components.ConnectedToggle(options, selected, onPick, height = 36.dp)
    }
}

// ---------------------------------------------------------------- arrange

@Composable
private fun ActionTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, iconRotation: Float = 0f) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction, 0.92f)
            .clip(MaterialTheme.shapes.large)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { Haptics.play(Haptic.TICK); onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp, 40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp).graphicsLayer { rotationZ = iconRotation }, tint = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun TileGroup(title: String, tiles: List<Triple<ImageVector, String, () -> Unit>>, rotations: Map<Int, Float> = emptyMap()) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
    tiles.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            row.forEachIndexed { i, (icon, label, action) ->
                ActionTile(icon, label, action, Modifier.weight(1f), rotations[tiles.indexOf(row[i])] ?: 0f)
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ArrangeBody(state: EditorState, count: Int) {
    val sel = state.selectedNodes
    GroupLabel(tr("Align", "Выровнять"))
    ConnectedActions(listOf(
        Triple(Icons.AutoMirrored.Outlined.AlignHorizontalLeft, tr("Left", "Слева")) { state.align(AlignOp.LEFT) },
        Triple(Icons.Outlined.AlignHorizontalCenter, tr("Center", "Центр")) { state.align(AlignOp.HCENTER) },
        Triple(Icons.AutoMirrored.Outlined.AlignHorizontalRight, tr("Right", "Справа")) { state.align(AlignOp.RIGHT) },
    ))
    ConnectedActions(listOf(
        Triple(Icons.Outlined.AlignVerticalTop, tr("Top", "Сверху")) { state.align(AlignOp.TOP) },
        Triple(Icons.Outlined.AlignVerticalCenter, tr("Middle", "Середина")) { state.align(AlignOp.VCENTER) },
        Triple(Icons.Outlined.AlignVerticalBottom, tr("Bottom", "Снизу")) { state.align(AlignOp.BOTTOM) },
    ))
    if (count >= 3) {
        ConnectedActions(listOf(
            Triple(Icons.Outlined.SwapHoriz, tr("Spread horizontally", "По горизонтали")) { state.distribute(true) },
            Triple(Icons.Outlined.SwapVert, tr("Spread vertically", "По вертикали")) { state.distribute(false) },
        ))
    }
    if (count >= 2) {
        ConnectedActions(listOf(
            Triple(Icons.Outlined.GridView, tr("Tidy up — even row or grid", "Упорядочить — ровный ряд или сетка")) { state.tidyUp() },
        ))
    }
    if (count >= 2) {
        GroupLabel(tr("Boolean", "Булевы операции"))
        ConnectedActions(listOf(
            Triple(MaketIcons.BoolUnion, tr("Union", "Объединить")) { state.booleanOp(app.maket.model.BoolOp.UNION) },
            Triple(MaketIcons.BoolSubtract, tr("Subtract", "Вычесть")) { state.booleanOp(app.maket.model.BoolOp.SUBTRACT) },
            Triple(MaketIcons.BoolIntersect, tr("Intersect", "Пересечь")) { state.booleanOp(app.maket.model.BoolOp.INTERSECT) },
            Triple(MaketIcons.BoolExclude, tr("Exclude", "Исключить")) { state.booleanOp(app.maket.model.BoolOp.EXCLUDE) },
        ))
        ConnectedActions(listOf(
            Triple(MaketIcons.ShapeBuilder, tr("Shape builder — split by lines and overlaps", "Конструктор фигур — деление линиями")) { state.startShapeBuilder() },
        ))
    }
    GroupLabel(tr("Layer order", "Порядок слоёв"))
    ConnectedActions(listOf(
        Triple(Icons.Outlined.FlipToFront, tr("To front", "Наверх")) { state.reorder(ZOrder.FRONT) },
        Triple(Icons.Outlined.ArrowUpward, tr("Forward", "Выше")) { state.reorder(ZOrder.FORWARD) },
        Triple(Icons.Outlined.ArrowDownward, tr("Backward", "Ниже")) { state.reorder(ZOrder.BACKWARD) },
        Triple(Icons.Outlined.FlipToBack, tr("To back", "Вниз")) { state.reorder(ZOrder.BACK) },
    ))
    GroupLabel(tr("Structure", "Структура"))
    listOf<Triple<ImageVector, String, () -> Unit>>(
        Triple(MaketIcons.Group, tr("Group", "Группа")) { state.group() },
        Triple(Icons.Outlined.LayersClear, tr("Ungroup", "Разгруппировать")) { state.ungroup() },
        Triple(MaketIcons.Frame, tr("Frame it", "Во фрейм")) { state.wrapInFrame() },
        Triple(MaketIcons.AutoLayout, tr("Auto layout", "Автолэйаут")) { state.addAutoLayout() },
        Triple(MaketIcons.Components, tr("Component", "Компонент")) { state.createComponent() },
        Triple(MaketIcons.Mask, tr("Mask", "Маска")) { state.useAsMask() },
    ).chunked(3).forEach { ConnectedActions(it) }
    val hidden = sel.all { !it.visible }
    val locked = sel.all { it.locked }
    ConnectedActions(
        listOf(
            Triple(Icons.Outlined.Flip, tr("Flip H", "Отразить вбок")) { state.flip(true) },
            Triple(Icons.Outlined.Flip, tr("Flip V", "Отразить вверх")) { state.flip(false) },
            Triple(if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (hidden) tr("Show", "Показать") else tr("Hide", "Скрыть")) { state.toggleVisible() },
            Triple(if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, if (locked) tr("Unlock", "Открепить") else tr("Lock", "Закрепить")) { state.toggleLocked() },
        ),
        rotations = mapOf(1 to 90f),
    )
}

// ---------------------------------------------------------------- export

@Composable
private fun ExportBody(state: EditorState) {
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf(ExportFormat.PNG) }
    var scale by remember { mutableStateOf(2f) }
    val sel = state.selectedNodes
    val targets: List<Node> = if (sel.isNotEmpty()) {
        val map = state.nodeMap
        sel.filter { n -> map.ancestors(n).none { it.id in state.selection } }
    } else state.topFrames().ifEmpty { state.nodes.filter { it.parentId == null && it.visible } }
    app.maket.ui.components.ConnectedToggle(ExportFormat.entries.map { it.label }, ExportFormat.entries.indexOf(format), { format = ExportFormat.entries[it] }, Modifier.padding(horizontal = H), height = 40.dp)
    val sized = format == ExportFormat.PNG || format == ExportFormat.JPG
    if (sized) {
        val scales = listOf(1f, 2f, 3f, 4f)
        app.maket.ui.components.ConnectedToggle(scales.map { "${it.toInt()}×" }, scales.indexOf(scale), { scale = scales[it] }, Modifier.padding(horizontal = H), height = 40.dp)
    }
    val what = when {
        targets.isEmpty() -> tr("Nothing to export", "Нечего экспортировать")
        targets.size == 1 -> targets[0].name
        sel.isEmpty() -> tr("All frames (${targets.size})", "Все фреймы (${targets.size})")
        else -> tr("Selection (${targets.size})", "Выделение (${targets.size})")
    }
    // Letters as shapes: the text looks the same in any program, whatever fonts it has
    var curves by remember { mutableStateOf(true) }
    if (format == ExportFormat.SVG && remember(targets, state.nodes) { targets.any { t -> t.type == NodeType.TEXT || t.isContainer && state.nodes.subtreeOf(t.id).any { it.type == NodeType.TEXT } } })
        SwitchRow(tr("Text as curves", "Текст кривыми"), curves) { curves = it }
    var exporting by remember { mutableStateOf(false) }
    var apart by remember { mutableStateOf(false) }
    // A PDF of several: a page for each, all on one page, or a file for each
    var pdf by remember { mutableStateOf(0) }
    if (format == ExportFormat.PDF && targets.size > 1) {
        val ways = if (sel.isEmpty()) listOf(0, 2) else listOf(0, 1, 2)
        app.maket.ui.components.ConnectedToggle(ways.map { when (it) { 0 -> tr("By pages", "Страницами"); 1 -> tr("On one page", "На одной"); else -> tr("Apart", "Отдельно") } }, ways.indexOf(pdf).coerceAtLeast(0), { pdf = ways[it] }, Modifier.padding(horizontal = H), height = 40.dp)
    } else if (sel.isNotEmpty() && targets.size > 1) app.maket.ui.components.ConnectedToggle(listOf(tr("In one file", "В одном файле"), tr("Each apart", "Каждый отдельно")), if (apart) 1 else 0, { apart = it == 1 }, Modifier.padding(horizontal = H), height = 40.dp)
    Row(Modifier.padding(horizontal = H)) {
        FilledTonalButton(
            enabled = targets.isNotEmpty() && !exporting,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val doc = state.document
                val pageNodes = state.nodes
                val measurer = state.measurer ?: return@FilledTonalButton
                Haptics.play(Haptic.CLICK)
                scope.launch {
                  exporting = true
                  try {
                    val several = format == ExportFormat.PDF && targets.size > 1
                    val pages = several && (pdf == 0 || pdf == 1 && sel.isEmpty())
                    val single = pages || targets.size == 1 || sel.isNotEmpty() && (if (several) pdf == 1 else !apart)
                    val groups = if (single) listOf(targets) else targets.map { listOf(it) }
                    var saved = 0
                    var where: String? = null
                    var lastName = ""
                    val names = HashSet<String>()
                    groups.forEach { group ->
                        val bytes = (if (pages) pagesApart(group, doc, pageNodes) else exportApart(format, group, doc, pageNodes, scale, curves)) ?: return@forEach
                        val plain = (if (group.size == 1) group[0].name else doc.name).replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim().ifEmpty { "noderaft" }
                        // (several layers of one name are several files)
                        var base = plain; var k = 2
                        while (!names.add(base.lowercase())) base = "$plain ${k++}"
                        val suffix = if (sized && scale != 1f) " @${scale.toInt()}x" else ""
                        val loc = withContext(ioDispatcher) { exportFile("$base$suffix.${format.ext}", bytes, format.mime) }
                        if (loc != null) { saved++; where = loc; lastName = "$base$suffix.${format.ext}" }
                    }
                    if (saved > 0) {
                        Haptics.play(Haptic.CONFIRM)
                        state.notice = Notice(tr("Exported · ", "Готово · ") + (if (saved == 1) lastName else tr("$saved files", "файлов: $saved")), where ?: "", openable = true)
                    } else state.toast(tr("Export failed", "Не удалось экспортировать"))
                  } finally { exporting = false }
                }
            },
        ) {
            // While it renders and saves: the progress indicator takes the icon's place
            if (exporting) app.maket.ui.components.Busy(Modifier, 18.dp)
            else Icon(Icons.Outlined.FileDownload, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (exporting) tr("Exporting…", "Экспортирую…") else tr("Export ", "Экспорт: ") + what, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    // What moves is saved as a film
    val film = sel.singleOrNull()?.id ?: targets.singleOrNull()?.id
    val moves = remember(state.page.nodes, film) { film != null && app.maket.motion.MotionScene(state.page.nodes).let { m -> m.times.any { it == film || m.isIn(it, film) } } }
    if (moves) {
        GroupLabel(tr("Animation", "Анимация"))
        FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); if (state.motion.on || state.motion.enter()) state.motion.film.open = true }, modifier = Modifier.padding(horizontal = H).fillMaxWidth()) {
            Icon(Icons.Outlined.Movie, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
            Text(if (app.maket.platform.canFilm) tr("Video or GIF", "Видео или GIF") else "GIF", maxLines = 1)
        }
    }
    // Figma: through the clipboard into an open design, or as a file for its home page
    GroupLabel("Figma")
    Row(Modifier.padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); state.copyForFigma() }, enabled = targets.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(tr("Copy layers", "Копировать"), maxLines = 1) }
        FilledTonalButton(
            onClick = {
                Haptics.play(Haptic.CLICK)
                if (sel.isEmpty()) app.maket.ui.home.sendFig(state.document)
                else app.maket.ui.home.sendFig(state.document, state.pageId, targets.map { it.id }.toSet(), targets.singleOrNull()?.name ?: state.document.name)
            }, enabled = targets.isNotEmpty(), modifier = Modifier.weight(1f),
        ) { Text(tr(".fig file", "Файл .fig"), maxLines = 1) }
    }
    if (sel.isNotEmpty()) TextButton(onClick = { Haptics.play(Haptic.CLICK); app.maket.ui.home.sendFig(state.document) }, modifier = Modifier.padding(horizontal = H - 8.dp)) { Text(tr("Whole design as a .fig file", "Весь дизайн файлом .fig")) }
    // As code: a Jetpack Compose screen (real M3 components) or a web page
    val one = targets.singleOrNull()
    if (one != null) {
        val clip = androidx.compose.ui.platform.LocalClipboardManager.current
        GroupLabel(tr("As code", "Как код"))
        fun save(name: String, code: String, mime: String) {
            clip.setText(androidx.compose.ui.text.AnnotatedString(code))
            Haptics.play(Haptic.CONFIRM)
            scope.launch {
                val loc = withContext(ioDispatcher) { exportFile(name, code.encodeToByteArray(), mime) }
                state.notice = Notice(tr("Copied and saved · $name", "Скопировано и сохранено · $name"), loc ?: "", openable = loc != null)
            }
        }
        val base = composeName(one.name)
        Row(Modifier.padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { save("$base.kt", state.composeFor(one.id), "text/x-kotlin") }, modifier = Modifier.weight(1f)) {
                Text("Compose", maxLines = 1)
            }
            FilledTonalButton(onClick = { save("$base.html", state.pageHtml(one.id), "text/html") }, modifier = Modifier.weight(1f)) {
                Text(tr("Web (HTML)", "Веб (HTML)"), maxLines = 1)
            }
        }
        Row(Modifier.padding(horizontal = H)) {
            FilledTonalButton(onClick = { save("${base.lowercase()}.xml", state.xmlLayoutFor(one.id), "text/xml") }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Android XML layout", "Разметка Android XML"), maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- page (nothing selected, desktop)

@Composable
private fun PageSection(state: EditorState, pick: (ColorTarget) -> Unit) {
    Text(tr("Page", "Страница"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = H, top = 16.dp, bottom = 8.dp))
    FieldRow {
        Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).clickable { pick(ColorTarget.PageBackground) }) {
            ColorSwatch(canvasBackground(state), size = 44.dp)
        }
        Text(
            if (state.page.background == 0L) tr("Background: auto", "Фон: авто") else tr("Background", "Фон") + " #" + state.page.background.toColor().toHex(),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (state.page.background != 0L) TextButton(onClick = { state.updatePage("page-bg-reset") { it.copy(background = 0L) } }) { Text(tr("Reset", "Сброс")) }
    }
    Spacer(Modifier.height(8.dp))
    SwatchStrip(state, state.page.background.takeIf { it != 0L }, onPick = { c -> state.updatePage("page-bg") { it.copy(background = c) } }, onCustom = { pick(ColorTarget.PageBackground) })
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
    var colorsSheet by remember { mutableStateOf(false) }
    if (colorsSheet) FileColorsSheet(state) { colorsSheet = false }
    FileColorsRow(state, Modifier.padding(horizontal = H, vertical = 8.dp)) { colorsSheet = true }
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(tr("Add a frame", "Добавить фрейм"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = H))
    Text(
        tr("Pick a screen size — the frame appears next to the others.", "Выберите размер экрана — фрейм появится рядом с остальными."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = H, vertical = 4.dp),
    )
    var openList by remember { mutableStateOf(1) }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        FramesDrop(openList == 1, { openList = if (openList == 1) 0 else 1 }) { p -> state.insertPresetFrame(p.w, p.h, p.title()) }
        MockupsDrop(state, openList == 2, { openList = if (openList == 2) 0 else 2 }) {}
    }
}

// ---------------------------------------------------------------- picker host

@Composable
fun ColorPickerFor(state: EditorState, target: ColorTarget?, compact: Boolean, onDismiss: () -> Unit) {
    if (target == null) return
    val n = state.selectedNodes.firstOrNull()
    val initial: Color = when (target) {
        is ColorTarget.FillAt -> n?.fills?.getOrNull(target.index)?.color?.toColor()
        is ColorTarget.StrokeAt -> n?.strokes?.getOrNull(target.index)?.color?.toColor()
        is ColorTarget.StopAt -> n?.fills?.getOrNull(target.fill)?.stops?.getOrNull(target.stop)?.color?.toColor()
        is ColorTarget.StrokeStopAt -> n?.strokes?.getOrNull(target.stroke)?.paint?.stops?.getOrNull(target.stop)?.color?.toColor()
        is ColorTarget.EffectColor -> n?.allEffects()?.getOrNull(target.index)?.color?.toColor()
        is ColorTarget.EffectColor2 -> n?.allEffects()?.getOrNull(target.index)?.color2?.toColor()
        ColorTarget.PageBackground -> canvasBackground(state)
        ColorTarget.SchemeSeed -> state.document.colorSeed.toColor()
        is ColorTarget.Replace -> target.from.toColor()
    } ?: Color.Black
    ColorPickerHost(
        title = when (target) {
            is ColorTarget.FillAt -> if (n?.type == NodeType.TEXT) tr("Text color", "Цвет текста") else tr("Fill", "Заливка")
            is ColorTarget.StrokeAt -> tr("Stroke", "Обводка")
            is ColorTarget.StopAt -> tr("Gradient stop", "Точка градиента")
            is ColorTarget.StrokeStopAt -> tr("Stroke gradient stop", "Точка градиента обводки")
            is ColorTarget.EffectColor -> tr("Effect color", "Цвет эффекта")
            is ColorTarget.EffectColor2 -> tr("Gradient end", "Конец градиента")
            ColorTarget.PageBackground -> tr("Page background", "Фон страницы")
            ColorTarget.SchemeSeed -> tr("Scheme colour", "Цвет схемы")
            is ColorTarget.Replace -> tr("Selection color", "Цвет выделения")
        },
        initial = initial,
        compact = compact,
        documentColors = documentColors(state),
        // The scheme's own base is picked from inside the scheme: no way round in circles
        state = state.takeIf { target != ColorTarget.SchemeSeed },
        onVariable = when (target) {
            is ColorTarget.FillAt -> { id -> state.bindFillVar(target.index, id) }
            is ColorTarget.StrokeAt -> { id -> state.bindStrokeVar(target.index, id) }
            else -> null
        },
        onChange = { c ->
            val v = c.toArgbLong()
            when (target) {
                is ColorTarget.FillAt -> state.updateSelected("fill-color") { nn ->
                    nn.copy(fills = nn.fills.mapIndexed { i, f -> if (i == target.index) f.copy(color = v, varId = null) else f }.ifEmpty { listOf(Fill(v)) })
                }
                is ColorTarget.StrokeAt -> state.updateSelected("stroke-color") { nn ->
                    nn.copy(strokes = nn.strokes.mapIndexed { i, s -> if (i == target.index) s.copy(color = v, varId = null) else s })
                }
                is ColorTarget.StopAt -> state.updateSelected("stop-color") { nn ->
                    nn.copy(fills = nn.fills.mapIndexed { i, f ->
                        if (i == target.fill) f.copy(stops = f.stops.mapIndexed { j, st -> if (j == target.stop) st.copy(color = v) else st }) else f
                    })
                }
                is ColorTarget.StrokeStopAt -> state.updateSelected("stroke-stop-color") { nn ->
                    nn.copy(strokes = nn.strokes.mapIndexed { i, st ->
                        val p = st.paint
                        if (i == target.stroke && p != null) st.copy(paint = p.copy(stops = p.stops.mapIndexed { j, g -> if (j == target.stop) g.copy(color = v) else g })) else st
                    })
                }
                is ColorTarget.EffectColor -> state.updateSelected("effect-color") { nn ->
                    nn.copy(shadow = null, effects = nn.allEffects().mapIndexed { i, e -> if (i == target.index) e.copy(color = v) else e })
                }
                is ColorTarget.EffectColor2 -> state.updateSelected("effect-color2") { nn ->
                    nn.copy(shadow = null, effects = nn.allEffects().mapIndexed { i, e -> if (i == target.index) e.copy(color2 = v or 0xFF000000L) else e })
                }
                ColorTarget.PageBackground -> state.updatePage("page-bg") { it.copy(background = v) }
                ColorTarget.SchemeSeed -> state.setColorScheme(SCHEME_CUSTOM, v or 0xFF000000L, record = state.document.colorScheme != SCHEME_CUSTOM)
                is ColorTarget.Replace -> { state.replaceSelectionColor(target.from, v); target.from = v }
            }
        },
        onDismiss = {
            // Your own colour stays among the file's schemes
            if (target == ColorTarget.SchemeSeed && state.document.colorScheme == SCHEME_CUSTOM) state.saveSchemeSeed(state.document.colorSeed)
            onDismiss()
        },
    )
}

private fun lerpArgb(a: Long, b: Long): Long {
    fun ch(v: Long, sh: Int) = (v shr sh) and 0xFF
    fun mix(sh: Int) = ((ch(a, sh) + ch(b, sh)) / 2) shl sh
    return mix(24) or mix(16) or mix(8) or mix(0)
}


private val FontWeights = listOf(
    100 to ("Thin" to "Тонкий"), 200 to ("Extra light" to "Сверхсветлый"), 300 to ("Light" to "Светлый"),
    400 to ("Regular" to "Обычный"), 500 to ("Medium" to "Средний"), 600 to ("Semibold" to "Полужирный"),
    700 to ("Bold" to "Жирный"), 800 to ("Extra bold" to "Сверхжирный"), 900 to ("Black" to "Black"),
)

/** Thin … Black, each tile previews the weight in the layer's own font. */
@Composable
private fun WeightPicker(n: Node, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val supported = n.availableWeights()
    val weights = FontWeights.filter { it.first in supported }.ifEmpty { FontWeights.filter { it.first == 400 } }
    val current = weights.minBy { kotlin.math.abs(it.first - n.fontWeight) }.first
    val fam = FontRegistry.family(n.fontFamily, n.fontSize) ?: n.font.family()
    LaunchedEffect(n.id, n.fontFamily, n.font) {
        val i = weights.indexOfFirst { it.first == current }
        if (i > 1) list.scrollToItem(i - 1)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = H), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Weight", "Насыщенность"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("${FontWeights.first { it.first == current }.second.let { tr(it.first, it.second) }} · $current", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
        LazyRow(
            state = list,
            modifier = Modifier.fadingEdges(horizontal = true, start = 12.dp, end = 24.dp),
            contentPadding = PaddingValues(horizontal = H),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(weights.size, key = { weights[it].first }) { i ->
                val (w, _) = weights[i]
                val on = w == current
                val bg by androidx.compose.animation.animateColorAsState(if (on) colors.primary else colors.surfaceContainerHighest, label = "w-bg")
                val fg by androidx.compose.animation.animateColorAsState(if (on) colors.onPrimary else colors.onSurface, label = "w-fg")
                val r by androidx.compose.animation.core.animateDpAsState(if (on) 28.dp else 16.dp, label = "w-r")
                Column(
                    Modifier.size(width = 64.dp, height = 68.dp).clip(RoundedCornerShape(r)).background(bg)
                        .clickable { Haptics.play(Haptic.TICK); onPick(w) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Aa", fontFamily = fam, fontWeight = androidx.compose.ui.text.font.FontWeight(w), fontSize = 22.sp, color = fg, maxLines = 1)
                    Text("$w", style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.8f))
                }
            }
        }
    }
}


@Composable
private fun DockAction(icon: ImageVector, label: String, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(width = 46.dp, height = 44.dp).pressScale(interaction, 0.9f).clip(shape).background(dockButtonColor())
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { Haptics.play(Haptic.CLICK); onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), tint = colors.onSurface) }
}


/** Interactions now live in Prototype mode: a way there from older shortcuts. */
@Composable
private fun PrototypeBody(state: EditorState, n: Node) {
    Hint(tr("Interactions are set up in Prototype mode.", "Взаимодействия настраиваются в режиме прототипа."))
    androidx.compose.material3.FilledTonalButton(
        onClick = { state.setPrototypeMode(true); state.dockOpen = true },
        modifier = Modifier.padding(horizontal = H, vertical = 8.dp),
    ) {
        Icon(Icons.Outlined.TouchApp, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(tr("Open Prototype mode", "Открыть режим прототипа"))
    }
}


// ======================================================================= the file's own components (Figma)

@Composable
private fun PurpleTitle(text: String, sub: String? = null) {
    val purple = Color(COMPONENT_PURPLE)
    Row(Modifier.fillMaxWidth().padding(horizontal = H, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(MaterialTheme.shapes.small).background(purple.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(MaketIcons.Components, null, Modifier.size(18.dp), tint = purple)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One property of a set: its values as chips ([selected] marked), tapping one calls [onPick]. */
@Composable
private fun VariantAxis(name: String, values: List<String>, selected: String?, onPick: (String) -> Unit) {
    GroupLabel(name)
    Row(
        Modifier.fillMaxWidth().slidingRow().padding(horizontal = H),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        values.forEach { v ->
            app.maket.ui.components.TonalChip(
                selected = v == selected,
                onClick = { if (v != selected) onPick(v) },
                label = { Text(v) },
                leadingIcon = if (v == selected) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

@Composable
private fun UserComponentBody(state: EditorState, n: Node) {
    val mains = state.selectedNodes.filter { it.isComponent && state.nodeMap[it.parentId ?: ""]?.isComponentSet != true }
    if (state.selectedNodes.size > 1) {
        if (mains.size >= 2) {
            PurpleTitle(tr("${mains.size} main components", "Главных компонентов: ${mains.size}"))
            FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); state.combineAsVariants() }, modifier = Modifier.fillMaxWidth().padding(horizontal = H)) {
                Icon(MaketIcons.Components, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Combine as variants", "Объединить в варианты"))
            }
            Hint(tr("Variants live in one set and switch in an instance's properties — or by themselves in Play with “Change to”.", "Варианты живут в одном наборе и переключаются в свойствах экземпляра — или сами в просмотре через «Сменить на»."))
        }
        return
    }
    when {
        n.mainId != null -> InstanceBody(state, n)
        n.isComponentSet -> SetBody(state, n)
        n.isComponent -> MainBody(state, n)
    }
    // A layer inside a main component: which properties drive it
    val main = if (n.isComponent) null else state.mainAround(n.id)
    if (main != null) LayerPropsBody(state, n, state.propOwner(main))
}

private fun CompPropType.label(): String = when (this) {
    CompPropType.TEXT -> tr("Text", "Текст")
    CompPropType.BOOLEAN -> tr("Boolean", "Вкл/выкл")
    CompPropType.SWAP -> tr("Instance swap", "Замена экземпляра")
}

/** Pick which property (of [type]) drives this layer, or make a new one. */
@Composable
private fun PropBindRow(state: EditorState, title: String, n: Node, owner: Node, type: CompPropType, current: String?) {
    val props = owner.componentProps.filter { it.type == type }
    GroupLabel(title)
    Row(
        Modifier.fillMaxWidth().slidingRow().padding(horizontal = H),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        app.maket.ui.components.TonalChip(selected = current == null, onClick = { if (current != null) state.bindProp(n.id, type, null) }, label = { Text(tr("None", "Нет")) })
        props.forEach { p ->
            app.maket.ui.components.TonalChip(
                selected = p.id == current, onClick = { Haptics.play(Haptic.TICK); state.bindProp(n.id, type, p.id) }, label = { Text(p.name) },
                leadingIcon = if (p.id == current) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null,
            )
        }
        app.maket.ui.components.TonalChip(selected = false, onClick = { Haptics.play(Haptic.CLICK); state.addCompProp(owner.id, type, n.id) }, label = { Text(tr("New", "Новое")) }, leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) })
    }
}

@Composable
private fun LayerPropsBody(state: EditorState, n: Node, owner: Node) {
    if (n.type == NodeType.TEXT) PropBindRow(state, tr("Text comes from", "Текст берётся из"), n, owner, CompPropType.TEXT, n.propText)
    PropBindRow(state, tr("Shown by", "Видимость берётся из"), n, owner, CompPropType.BOOLEAN, n.propVisible)
    if (n.mainId != null) PropBindRow(state, tr("Swapped by", "Замена берётся из"), n, owner, CompPropType.SWAP, n.propSwap)
    Hint(tr("Instances get a field for each property: type a text, switch a layer on or off, swap a nested instance.", "У экземпляров для каждого свойства появится поле: ввести текст, включить или выключить слой, заменить вложенный экземпляр."))
}

/** The list of a component's (or set's) properties: rename, remove, add. */
@Composable
private fun PropsEditor(state: EditorState, owner: Node) {
    GroupLabel(tr("Properties", "Свойства"))
    owner.componentProps.forEach { p ->
        var name by remember(owner.id, p.id) { mutableStateOf(p.name) }
        Row(Modifier.fillMaxWidth().padding(horizontal = H), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.OutlinedTextField(
                value = name, onValueChange = { name = it; state.renameCompProp(owner.id, p.id, it) },
                label = { Text(p.type.label()) }, singleLine = true, shape = MaterialTheme.shapes.large, modifier = Modifier.weight(1f),
            )
            app.maket.ui.components.TipIconButton(Icons.Outlined.Delete, tr("Remove property", "Удалить свойство"), { Haptics.play(Haptic.CLICK); state.deleteCompProp(owner.id, p.id) })
        }
    }
    Row(
        Modifier.fillMaxWidth().slidingRow().padding(horizontal = H),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(CompPropType.TEXT, CompPropType.BOOLEAN, CompPropType.SWAP).forEach { t ->
            app.maket.ui.components.TonalChip(selected = false, onClick = { Haptics.play(Haptic.CLICK); state.addCompProp(owner.id, t) }, label = { Text(t.label()) }, leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) })
        }
    }
    if (owner.componentProps.isNotEmpty()) Hint(tr("Select a layer inside to connect it to a property.", "Выделите слой внутри, чтобы связать его со свойством."))
}

@Composable
private fun InstanceBody(state: EditorState, n: Node) {
    run {
        val ids = state.nodes.descendantIds(n.id)
        val icons = state.nodes.filter { it.id in ids && it.type == NodeType.PATH && it.isIconLike() }
        if (icons.isNotEmpty()) IconSwapRow(state, icons, single = false)
    }
    val found = state.mainOf(n)
    if (found == null) {
        PurpleTitle(n.name, tr("Its main component was deleted", "Главный компонент удалён"))
        FilledTonalButton(onClick = { state.detachInstance(n.id) }, modifier = Modifier.fillMaxWidth().padding(horizontal = H)) { Text(tr("Detach instance", "Отсоединить экземпляр")) }
        return
    }
    val (main, pageNodes) = found
    val set = pageNodes.firstOrNull { it.id == main.parentId && it.isComponentSet }
    PurpleTitle(set?.name ?: main.name, tr("Instance — follows its main component", "Экземпляр — следует за главным компонентом"))
    if (set != null) {
        val variants = pageNodes.variantsOf(set.id)
        val mine = variantProps(main.name)
        variantAxes(variants).forEach { (axis, values) ->
            VariantAxis(axis, values, mine[axis]) { v -> state.setVariant(n.id, axis, v) }
        }
    }
    state.instanceProps(n).forEach { p ->
        val cur = state.nodes.currentPropValue(n, p)
        when (p.type) {
            CompPropType.TEXT -> {
                var v by remember(n.id, p.id) { mutableStateOf(cur.orEmpty()) }
                androidx.compose.material3.OutlinedTextField(
                    value = v, onValueChange = { v = it; state.setInstanceProp(n.id, p.id, it, "iprop-${n.id}-${p.id}") },
                    label = { Text(p.name) }, singleLine = v.length < 40, shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = H),
                )
            }
            CompPropType.BOOLEAN -> SwitchRow(p.name, cur != "false") { on -> state.setInstanceProp(n.id, p.id, on.toString()) }
            CompPropType.SWAP -> {
                val options = remember(state.document) { state.mainComponents() }
                val curMain = cur?.let { id -> state.document.allNodes().firstOrNull { it.id == id } }
                VariantAxis(p.name, options.map { it.name }, options.firstOrNull { it.id == cur || it.id == curMain?.parentId }?.name) { name ->
                    options.firstOrNull { it.name == name }?.let { state.setInstanceProp(n.id, p.id, it.id) }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = H, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.OutlinedButton(onClick = { state.goToMain(n.id) }, modifier = Modifier.weight(1f)) { Text(tr("Main", "Главный"), maxLines = 1) }
        androidx.compose.material3.OutlinedButton(onClick = { state.resetInstance(n.id) }, modifier = Modifier.weight(1f)) { Text(tr("Reset", "Сбросить"), maxLines = 1) }
        androidx.compose.material3.OutlinedButton(onClick = { state.detachInstance(n.id) }, modifier = Modifier.weight(1f)) { Text(tr("Detach", "Отсоединить"), maxLines = 1) }
    }
    Hint(tr("Change any layer inside — your changes stay when the main component changes or the variant is switched.", "Меняйте любой слой внутри — изменения сохранятся, когда изменится главный компонент или вариант."))
}

@Composable
private fun MainBody(state: EditorState, n: Node) {
    val count = remember(state.document) { state.document.allNodes().count { it.mainId == n.id } }
    val set = state.nodeMap[n.parentId ?: ""]?.takeIf { it.isComponentSet }
    PurpleTitle(
        if (set != null) set.name else n.name,
        if (set != null) tr("Variant", "Вариант") + " · " + tr("instances: $count", "экземпляров: $count") else tr("Instances: $count", "Экземпляров: $count"),
    )
    if (set != null) {
        variantProps(n.name).forEach { (k, v) ->
            var value by remember(n.id, k) { mutableStateOf(v) }
            androidx.compose.material3.OutlinedTextField(
                value = value,
                onValueChange = { value = it; if (it.isNotBlank() && ',' !in it && '=' !in it) state.setVariantValue(n.id, k, it) },
                label = { Text(k) }, singleLine = true, shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = H),
            )
        }
    }
    if (set == null) PropsEditor(state, n)
    Row(Modifier.fillMaxWidth().padding(horizontal = H, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); state.addVariant(n.id) }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Add variant", "Вариант"), maxLines = 1)
        }
        androidx.compose.material3.OutlinedButton(onClick = { state.insertInstanceBeside(n.id) }, modifier = Modifier.weight(1f)) { Text(tr("Instance", "Экземпляр"), maxLines = 1) }
    }
    Hint(
        if (set != null) tr("To make it interactive: Prototype → an interaction with “Change to” another variant.", "Чтобы он стал интерактивным: Прототип → взаимодействие «Сменить на» другой вариант.")
        else tr("Every instance follows changes made here. Add variants for states (pressed, on/off…).", "Все экземпляры следуют за изменениями здесь. Добавьте варианты для состояний (нажат, вкл/выкл…).")
    )
}

@Composable
private fun SetBody(state: EditorState, n: Node) {
    val variants = state.nodes.variantsOf(n.id)
    PurpleTitle(n.name, tr("Variants: ${variants.size}", "Вариантов: ${variants.size}"))
    variantAxes(variants).forEach { (axis, values) ->
        var name by remember(n.id, axis) { mutableStateOf(axis) }
        androidx.compose.material3.OutlinedTextField(
            value = name,
            onValueChange = { name = it; if (it.isNotBlank() && ',' !in it && '=' !in it) state.renameVariantProp(n.id, axis, it) },
            label = { Text(tr("Property", "Свойство")) }, singleLine = true, shape = MaterialTheme.shapes.large,
            supportingText = { Text(values.joinToString(" · "), maxLines = 1) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = H),
        )
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = H, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); state.addVariant(n.id) }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Variant", "Вариант"), maxLines = 1)
        }
        androidx.compose.material3.OutlinedButton(onClick = { state.addVariantProp(n.id) }, modifier = Modifier.weight(1f)) { Text(tr("Property", "Свойство"), maxLines = 1) }
    }
    PropsEditor(state, n)
    androidx.compose.material3.OutlinedButton(onClick = { state.insertInstanceBeside(n.id) }, modifier = Modifier.fillMaxWidth().padding(horizontal = H)) { Text(tr("Add an instance", "Добавить экземпляр")) }
}


/** A small square vector, or one named like a library icon. */
fun Node.isIconLike(): Boolean = type == NodeType.PATH && (name.startsWith("Icon / ") || (w <= 64f && h <= 64f && segs.isNotEmpty() && kotlin.math.abs(w - h) <= maxOf(w, h) * 0.5f))

/** The icons of a layer / component: each with its picture; tap to choose another from the libraries. */
@Composable
private fun IconSwapRow(state: EditorState, icons: List<Node>, single: Boolean) {
    val colors = MaterialTheme.colorScheme
    if (!single) GroupLabel(tr("Icons", "Иконки"))
    Row(
        Modifier.fillMaxWidth().slidingRow().padding(horizontal = H, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        icons.forEach { ic ->
            Row(
                Modifier.clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHighest)
                    .clickable { Haptics.play(Haptic.CLICK); state.swapIcon(ic.id) }
                    .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val path = remember(ic.segs, ic.w, ic.h) { ic.copy(x = 0f, y = 0f, rotation = 0f).outline() }
                val tint = colors.onSurface
                Box(Modifier.size(36.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerLow), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
                        val k = size.width / max(ic.w, ic.h).coerceAtLeast(1f)
                        scale(k, k, Offset.Zero) { drawPath(path, tint) }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(ic.name.removePrefix("Icon / ").take(18), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(20.dp), tint = colors.primary)
            }
        }
    }
}


/** A glass / material swatch from the iOS kit: switch it to another material (its size and place stay). */
@Composable
private fun MaterialBody(state: EditorState, n: Node) {
    val current = IosMaterials.firstOrNull { it.key == n.libKey }
    Text(current?.note() ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = H))
    listOf(
        tr("Liquid Glass", "Liquid Glass") to IosMaterials.filter { it.key.startsWith("ios-glass") },
        tr("Materials", "Материалы") to IosMaterials.filter { it.key.startsWith("ios-mat") },
        tr("Progressive blur", "Прогрессивное размытие") to IosMaterials.filter { it.key.startsWith("ios-edge") || it.key == "ios-progressive" },
    ).forEach { (title, items) ->
        GroupLabel(title)
        Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = H), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                val sel = item.key == n.libKey
                app.maket.ui.components.TonalChip(
                    selected = sel,
                    onClick = {
                        if (!sel) {
                            val proto = item.build(Offset.Zero).first()
                            state.updateNode(n.id) { it.copy(libKey = item.key, effects = proto.effects, shadow = null, fills = proto.fills) }
                            Haptics.play(Haptic.TICK)
                        }
                    },
                    label = { Text(item.title()) },
                    leadingIcon = if (sel) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null,
                )
            }
        }
    }
    Hint(tr("Put it over a picture or content — glass and blur show what is behind. Fine-tune in Effects.", "Положите поверх картинки или контента — стекло и размытие показывают то, что под ними. Точная настройка — в «Эффектах»."))
}


/** An image fill: the picture, how it covers the layer (Figma: Fill · Fit · Stretch · Tile), replace, hide, remove. */
@Composable
private fun ImageFillEditor(state: EditorState, n: Node, f: Fill, upd: (String?, (Fill) -> Fill) -> Unit, remove: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val bmp = remember(f.imageId, state.document.images.size) { state.imageCache.get(f.imageId, state.document.images) }
    Row(Modifier.fillMaxWidth().padding(horizontal = H, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHighest).clickable { state.requestImageFill(n.id) }) {
            if (bmp != null) androidx.compose.foundation.Image(bmp, tr("Photo", "Фото"), Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Image", "Изображение"), style = MaterialTheme.typography.titleSmall)
            Text(bmp?.let { "${it.width} × ${it.height}" } ?: "", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        // In a stack of fills the row above has these
        if (remove != null) {
            IconButton(onClick = { upd(null) { it.copy(visible = !it.visible) } }) {
                Icon(if (f.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, tr("Show / hide", "Показать / скрыть"))
            }
            IconButton(onClick = remove) { Icon(Icons.Outlined.Delete, tr("Remove", "Удалить")) }
        }
    }
    ChipRow(listOf(0 to tr("Fill", "Заполнить"), 1 to tr("Fit", "Вписать"), 2 to tr("Stretch", "Растянуть"), 3 to tr("Tile", "Плитка")), if (f.place.isEmpty()) f.imageMode else -1) { k -> upd(null) { it.copy(imageMode = k, place = emptyList()) } }
    if (f.imageMode == 3) CompactSlider(tr("Tile size", "Размер плитки"), f.tile * 100f, 5f..200f, "%", default = 100f, fieldMax = 2000f) { v -> upd("fill-tile") { it.copy(tile = v / 100f) } }
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(onClick = { state.requestImageFill(n.id) }) {
            Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Replace", "Заменить"))
        }
        TextButton(onClick = { Haptics.play(Haptic.TICK); upd(null) { it.copy(turn = (it.turn + 1) % 4) } }) {
            Icon(Icons.Outlined.RotateRight, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Rotate", "Повернуть"))
        }
    }
    CompactSlider(tr("Opacity", "Непрозрачность"), f.opacity * 100f, 0f..100f, "%", default = 100f) { v -> upd("fill-op") { it.copy(opacity = v / 100f) } }
    PhotoAdjustBlock(state, f.imageId, f.adjust ?: app.maket.model.ImageAdjust.None, "fillimg") { key, g ->
        upd(key) { ff -> ff.copy(adjust = g(ff.adjust ?: app.maket.model.ImageAdjust.None).takeIf { !it.isZero }) }
    }
}
