// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.ui.components.onRightClick
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.UploadFile
import app.maket.model.title
import androidx.compose.material.icons.outlined.ContentPaste
import app.maket.model.normalized
import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.indication
import app.maket.ui.components.fadingEdges
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import app.maket.ui.components.Cell
import app.maket.ui.components.CellGrid
import app.maket.ui.components.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import app.maket.ui.components.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import app.maket.ui.components.CellTone
import app.maket.ui.components.Radius
import app.maket.ui.components.UiShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.FramePreset
import app.maket.model.FramePresets
import app.maket.model.bounds
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.icons.MaketIcons
import app.maket.ui.pressScale
import app.maket.ui.tr
import kotlin.math.min

/** A frame chip: tap to fly to the frame, long press to select it. */
@Composable
fun FrameChip(state: EditorState, f: app.maket.model.Node) {
    val selected = f.id in state.selection
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh, Motion.effects(), label = "chip")
    val interaction = remember { MutableInteractionSource() }
    Surface(shape = CircleShape, color = bg, shadowElevation = 2.dp, modifier = Modifier.pressScale(interaction, 0.94f)) {
        Row(
            Modifier
                .then(Modifier.onRightClick { state.selection = setOf(f.id) } )
                .combinedClickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    onClick = {
                        Haptics.play(Haptic.TICK)
                        state.zoomToRect(f.bounds(), maxScale = 4f)
                    },
                    onLongClick = {
                        Haptics.play(Haptic.LONG_PRESS)
                        state.selection = setOf(f.id)
                    },
                )
                .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(MaketIcons.Frame, null, Modifier.size(16.dp), tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(f.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (selected) colors.onSecondaryContainer else colors.onSurface)
        }
    }
}

// ------------------------------------------------------------------ insert panel

/**
 * What can be put on the canvas, behind the toolbar's "+": the libraries, the plain elements, frames and device mockups by size,
 * import and pages. Expressive: joined white cards on the tinted sheet, each picture in a shape of its own that rounds out under
 * the finger. Material 3: lists with tonal avatars and a grid of tonal tiles with their names under them.
 */
@Composable
fun InsertSheet(state: EditorState, onInsertImage: () -> Unit, onImportSvg: () -> Unit = {}, onPasteSvg: () -> Unit = {}, onDismiss: () -> Unit) {
    val e = app.maket.ui.theme.isExpressive
    fun center() = state.toWorld(state.canvasCenter())
    fun done(action: () -> Unit) {
        onDismiss()
        action()
    }
    fun openLibrary(tab: Int) = done {
        state.libraryTab = tab
        state.libraryOpen = true
        state.dockOpen = false
    }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, halfFraction = 0.62f) {
        app.maket.ui.components.SheetTitle(tr("Add", "Добавить"))
        // (Expressive: what scrolls goes behind a rounded edge, as in the properties)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp).then(if (e) Modifier.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) else Modifier).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            val icons = androidx.compose.material.icons.Icons.Outlined
            InsertList(listOf(
                Entry(MaketIcons.Components, tr("Components", "Компоненты"), tr("Material 3 and iOS 26", "Material 3 и iOS 26"), UiShapes.Cookie9, CellTone.PRIMARY) { openLibrary(0) },
                Entry(MaketIcons.Icons, tr("Icons", "Иконки"), tr("Material Symbols and iOS-style", "Material Symbols и в стиле iOS"), UiShapes.Cushion, CellTone.SECONDARY) { openLibrary(2) },
                Entry(MaketIcons.Star, tr("Shapes", "Фигуры"), tr("Ready-made shapes and arrows", "Готовые фигуры и стрелки"), UiShapes.Flower, CellTone.TERTIARY) { openLibrary(1) },
                Entry(icons.Image, tr("Image", "Изображение"), tr("From your photos or files", "Из галереи или файлов"), UiShapes.Cookie6, CellTone.PRIMARY) { done { onInsertImage() } },
                Entry(icons.Movie, tr("Video", "Видео"), tr("Plays on the canvas and in Play mode", "Играет на холсте и в просмотре"), UiShapes.Sunny, CellTone.SECONDARY) { done { state.pickVideo?.invoke(null) } },
            ), opens = true)
            Section(tr("Elements", "Элементы"))
            // Each stands in the shape it is: a square one, a round one, a pentagon, a star
            val elements = listOf(
                Cell(MaketIcons.Text, tr("Text", "Текст"), shape = UiShapes.Cookie9, tone = CellTone.PRIMARY) { done { state.createText(center()) } },
                Cell(MaketIcons.Frame, tr("Frame", "Фрейм"), shape = UiShapes.Cushion, tone = CellTone.SECONDARY) { done { state.createAt(center(), Tool.FRAME) } },
                Cell(MaketIcons.Rectangle, Tool.RECT.label, shape = UiShapes.Cushion, tone = CellTone.SECONDARY) { done { state.createAt(center(), Tool.RECT) } },
                Cell(MaketIcons.Ellipse, Tool.ELLIPSE.label, shape = UiShapes.Circle, tone = CellTone.TERTIARY) { done { state.createAt(center(), Tool.ELLIPSE) } },
                Cell(MaketIcons.Line, Tool.LINE.label, shape = UiShapes.Cookie12, tone = CellTone.TERTIARY) { done { state.createAt(center(), Tool.LINE) } },
                Cell(MaketIcons.Arrow, Tool.ARROW.label, shape = UiShapes.Cookie6, tone = CellTone.PRIMARY) { done { state.createAt(center(), Tool.ARROW) } },
                Cell(MaketIcons.Polygon, Tool.POLYGON.label, shape = UiShapes.Pentagon, tone = CellTone.PRIMARY) { done { state.createAt(center(), Tool.POLYGON) } },
                Cell(MaketIcons.Star, Tool.STAR.label, shape = UiShapes.Flower, tone = CellTone.SECONDARY) { done { state.createAt(center(), Tool.STAR) } },
            )
            if (e) CellGrid(elements) else TileGrid(elements)
            // Frames and device mockups: two lists that drop down in place, one open at a time
            Section(tr("Screens", "Экраны"))
            var openList by remember { mutableStateOf(0) }
            Column(verticalArrangement = Arrangement.spacedBy(if (e) 3.dp else 2.dp)) {
                FramesDrop(openList == 1, { openList = if (openList == 1) 0 else 1 }) { p -> done { state.insertPresetFrame(p.w, p.h, p.title()) } }
                MockupsDrop(state, openList == 2, { openList = if (openList == 2) 0 else 2 }) { onDismiss() }
            }
            Section(tr("More", "Ещё"))
            InsertList(listOf(
                Entry(icons.UploadFile, tr("SVG or XML file", "Файл SVG или XML"), tr("SVG, Android vector drawable or layout — as editable layers", "SVG, вектор или разметка Android — редактируемыми слоями"), UiShapes.Cushion, CellTone.SECONDARY) { done { onImportSvg() } },
                Entry(icons.ContentPaste, tr("Paste SVG or XML", "Вставить SVG или XML"), tr("Code from Figma, an icon site or Android Studio", "Код из Figma, с сайта иконок или из Android Studio"), UiShapes.Cookie12, CellTone.TERTIARY) { done { onPasteSvg() } },
                Entry(icons.PostAdd, tr("New page", "Новая страница"), tr("An empty canvas in this file", "Пустой холст в этом файле"), UiShapes.Cookie6, CellTone.PRIMARY) { done { state.addPage() } },
            ), opens = false)
        }
    }
}

private class Entry(val icon: ImageVector, val title: String, val line: String, val shape: Radius, val tone: CellTone, val go: () -> Unit)

/** Places to take things from, one under another; [opens]: they lead somewhere, and say so with a chevron. */
@Composable
private fun InsertList(list: List<Entry>, opens: Boolean) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    app.maket.ui.components.SegmentedGroup(topDivider = false, color = if (e) app.maket.ui.components.cellColor() else colors.surfaceContainer, gap = 3.dp) {
        for (x in list) item {
            app.maket.ui.components.SegmentedItem(
                x.title, supporting = x.line, onClick = x.go, haptic = Haptic.CLICK,
                leading = {
                    if (e) {
                        val (box, ink) = when (x.tone) {
                            CellTone.PRIMARY -> colors.primaryContainer to colors.onPrimaryContainer
                            CellTone.SECONDARY -> colors.secondaryContainer to colors.onSecondaryContainer
                            CellTone.TERTIARY -> colors.tertiaryContainer to colors.onTertiaryContainer
                        }
                        app.maket.ui.components.ShapeAvatar(x.shape, box, app.maket.ui.components.LocalSegmentPress.current?.value == true, size = 48.dp) { Icon(x.icon, null, Modifier.size(24.dp), tint = ink) }
                    } else Box(Modifier.size(40.dp).clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) { Icon(x.icon, null, Modifier.size(22.dp), tint = colors.onSecondaryContainer) }
                },
                trailing = if (opens) ({ Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant) }) else null,
            )
        }
    }
}

/** Material 3: tonal tiles four in a row, their whole names under them. */
@Composable
private fun TileGrid(cells: List<Cell>) {
    val colors = MaterialTheme.colorScheme
    app.maket.ui.components.LabelledGrid(cells.map { it.label }, Modifier.layout { m, c ->
        // (the grid keeps 12 dp to its own sides; here its tiles line up with the lists)
        val more = 24.dp.roundToPx(); val p = m.measure(c.copy(minWidth = c.maxWidth + more, maxWidth = c.maxWidth + more)); layout(c.maxWidth, p.height) { p.place(-more / 2, 0) }
    }) { cols, w, label ->
        cells.chunked(cols).forEach { line ->
            Row {
                line.forEach { cell ->
                    val source = remember { MutableInteractionSource() }
                    Column(
                        Modifier.width(w).clickable(source, null) { Haptics.play(Haptic.CLICK); cell.onClick() }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(width = 72.dp, height = 56.dp).clip(RoundedCornerShape(16.dp)).background(colors.secondaryContainer).indication(source, ripple()), contentAlignment = Alignment.Center) {
                            Icon(cell.icon, null, Modifier.size(24.dp), tint = colors.onSecondaryContainer)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(cell.label, style = label, color = colors.onSurface, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** A section heading in a sheet. */
@Composable
private fun Section(title: String) = Text(
    title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 8.dp, top = if (app.maket.ui.theme.isExpressive) 24.dp else 20.dp, bottom = 10.dp),
)
