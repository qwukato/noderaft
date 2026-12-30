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

/** Insert panel behind the toolbar FAB: library, elements, frames by device, import and pages. */
@Composable
fun InsertSheet(state: EditorState, onInsertImage: () -> Unit, onImportSvg: () -> Unit = {}, onPasteSvg: () -> Unit = {}, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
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
    val chevron: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
    }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.6f) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // M3: a title-large heading 8 dp in from the list; Expressive: the emphasized headline
            Text(
                tr("Add", "Добавить"),
                style = if (e) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = if (e) 8.dp else 0.dp, top = 4.dp, bottom = if (e) 16.dp else 8.dp),
            )
            // What designs begin with comes first: the plain shapes, then the screens
            val elements = listOf(
                Cell(MaketIcons.Text, tr("Text", "Текст")) { done { state.createText(center()) } },
                Cell(MaketIcons.Frame, tr("Frame", "Фрейм")) { done { state.createAt(center(), Tool.FRAME) } },
                Cell(MaketIcons.Rectangle, Tool.RECT.label) { done { state.createAt(center(), Tool.RECT) } },
                Cell(MaketIcons.Ellipse, Tool.ELLIPSE.label) { done { state.createAt(center(), Tool.ELLIPSE) } },
                Cell(MaketIcons.Line, Tool.LINE.label) { done { state.createAt(center(), Tool.LINE) } },
                Cell(MaketIcons.Arrow, Tool.ARROW.label) { done { state.createAt(center(), Tool.ARROW) } },
                Cell(MaketIcons.Polygon, Tool.POLYGON.label) { done { state.createAt(center(), Tool.POLYGON) } },
                Cell(MaketIcons.Star, Tool.STAR.label) { done { state.createAt(center(), Tool.STAR) } },
            )
            CellGrid(elements)
            // Frames and device mockups: two lists that drop down in place, one open at a time
            Section(tr("Screens", "Экраны"), divider = !e)
            var openList by remember { mutableStateOf(0) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PopularScreens { p -> done { state.insertPresetFrame(p.w, p.h, p.title()) } }
                FramesDrop(openList == 1, { openList = if (openList == 1) 0 else 1 }) { p -> done { state.insertPresetFrame(p.w, p.h, p.title()) } }
                MockupsDrop(state, openList == 2, { openList = if (openList == 2) 0 else 2 }) { onDismiss() }
            }
            Section(tr("Library", "Библиотека"), divider = !e)
            app.maket.ui.components.SegmentedGroup(topDivider = false) {
                item { app.maket.ui.components.SegmentedItem(tr("Components", "Компоненты"), supporting = tr("Material 3 and iOS 26", "Material 3 и iOS 26"), icon = MaketIcons.Components, onClick = { Haptics.play(Haptic.CLICK); openLibrary(0) }, trailing = chevron) }
                item { app.maket.ui.components.SegmentedItem(tr("Icons", "Иконки"), supporting = tr("Material Symbols and iOS-style", "Material Symbols и в стиле iOS"), icon = MaketIcons.Icons, onClick = { Haptics.play(Haptic.CLICK); openLibrary(2) }, trailing = chevron) }
                item { app.maket.ui.components.SegmentedItem(tr("Shapes", "Фигуры"), supporting = tr("Ready-made shapes and arrows", "Готовые фигуры и стрелки"), icon = MaketIcons.Star, onClick = { Haptics.play(Haptic.CLICK); openLibrary(1) }, trailing = chevron) }
                item { app.maket.ui.components.SegmentedItem(tr("Image", "Изображение"), supporting = tr("From your photos or files", "Из галереи или файлов"), icon = androidx.compose.material.icons.Icons.Outlined.Image, onClick = { Haptics.play(Haptic.CLICK); done { onInsertImage() } }, trailing = chevron) }
                item { app.maket.ui.components.SegmentedItem(tr("Video", "Видео"), supporting = tr("Plays on the canvas and in Play mode", "Играет на холсте и в просмотре"), icon = androidx.compose.material.icons.Icons.Outlined.Movie, onClick = { Haptics.play(Haptic.CLICK); done { state.pickVideo?.invoke(null) } }, trailing = chevron) }
            }
            // Import and page actions
            Spacer(Modifier.height(if (e) 24.dp else 8.dp))
            app.maket.ui.components.SegmentedGroup(title = tr("More", "Ещё")) {
                item { app.maket.ui.components.SegmentedItem(tr("SVG or XML file", "Файл SVG или XML"), supporting = tr("SVG, Android vector drawable or layout — as editable layers", "SVG, вектор или разметка Android — редактируемыми слоями"), icon = androidx.compose.material.icons.Icons.Outlined.UploadFile, onClick = { Haptics.play(Haptic.CLICK); done { onImportSvg() } }) }
                item { app.maket.ui.components.SegmentedItem(tr("Paste SVG or XML", "Вставить SVG или XML"), supporting = tr("Code from Figma, an icon site or Android Studio", "Код из Figma, с сайта иконок или из Android Studio"), icon = androidx.compose.material.icons.Icons.Outlined.ContentPaste, onClick = { Haptics.play(Haptic.CLICK); done { onPasteSvg() } }) }
                item { app.maket.ui.components.SegmentedItem(tr("New page", "Новая страница"), icon = androidx.compose.material.icons.Icons.Outlined.PostAdd, onClick = { Haptics.play(Haptic.CLICK); done { state.addPage() } }) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A section heading in a sheet: primary title-small; in Material 3 with a divider above it. */
@Composable
private fun Section(title: String, divider: Boolean = false) {
    if (divider) HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = if (app.maket.ui.theme.isExpressive) 16.dp else 0.dp, top = if (app.maket.ui.theme.isExpressive) 24.dp else 16.dp, bottom = 10.dp),
    )
}
