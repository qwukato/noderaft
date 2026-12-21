// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.ui.components.onRightClick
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
import androidx.compose.foundation.verticalScroll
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

/**
 * One basic element in the Add sheet: icon beside its full name (two to a row, so "Прямоугольник" is never cut
 * down to "Прямоуг.").
 *
 * Material 3: a filled card (12 dp), 24 dp icon, ripple only.
 * Material 3 Expressive: a filled card (16 dp) with the icon in a round tonal container.
 */
@Composable
private fun InsertTile(icon: ImageVector, label: String, index: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val pressed by interaction.collectIsPressedAsState()
    // Filled card: 12 dp (M3) / 16 dp (Expressive, large corners); a press answers with the ripple
    val shape = RoundedCornerShape(if (e) 16.dp else 12.dp)
    Row(
        modifier
            .pressScale(interaction, 0.96f)
            .height(if (e) 64.dp else 56.dp)
            .clip(shape)
            .background(if (e) colors.surfaceContainerHigh else app.maket.ui.theme.fillColor())
            .combinedClickable(interactionSource = interaction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(start = if (e) 12.dp else 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (e) {
            val tones = listOf(colors.primaryContainer to colors.onPrimaryContainer, colors.secondaryContainer to colors.onSecondaryContainer, colors.tertiaryContainer to colors.onTertiaryContainer)
            val (bg, fg) = tones[index % tones.size]
            // The icon in a 40 dp round tonal container, as in the Expressive lists
            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(bg), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = fg)
            }
        } else Icon(icon, null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        app.maket.ui.components.FitText(label, MaterialTheme.typography.labelLarge, colors.onSurface, Modifier.weight(1f))
    }
}

private class LibCard(val icon: ImageVector, val title: String, val line: String, val tone: Int, val onClick: () -> Unit)

/** Expressive Add sheet: one library as a filled card (16 dp) — a 48 dp tonal icon container, title and a line. */
@Composable
private fun LibraryCard(c: LibCard, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val tones = listOf(colors.primaryContainer to colors.onPrimaryContainer, colors.secondaryContainer to colors.onSecondaryContainer, colors.tertiaryContainer to colors.onTertiaryContainer, colors.secondaryContainer to colors.onSecondaryContainer)
    val (bg, fg) = tones[c.tone % tones.size]
    Column(
        modifier.pressScale(interaction, 0.96f).clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = c.onClick)
            .padding(16.dp),
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(bg), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, Modifier.size(24.dp), tint = fg)
        }
        Spacer(Modifier.height(16.dp))
        Text(c.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(c.line, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2)
    }
}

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
            // Libraries. Material 3: a grouped list. Expressive: four cards, two by two — each a tonal icon
            // container over its name and a short line, the most used things first and largest on the sheet
            if (false) {
                val libs = listOf(
                    LibCard(MaketIcons.Components, tr("Components", "Компоненты"), tr("Material 3 and iOS 26", "Material 3 и iOS 26"), 0) { Haptics.play(Haptic.CLICK); openLibrary(0) },
                    LibCard(MaketIcons.Icons, tr("Icons", "Иконки"), tr("Material Symbols, iOS-style", "Material Symbols и iOS"), 1) { Haptics.play(Haptic.CLICK); openLibrary(2) },
                    LibCard(MaketIcons.Star, tr("Shapes", "Фигуры"), tr("Shapes and arrows", "Фигуры и стрелки"), 2) { Haptics.play(Haptic.CLICK); openLibrary(1) },
                    LibCard(androidx.compose.material.icons.Icons.Outlined.Image, tr("Image", "Изображение"), tr("Photos or files", "Галерея или файлы"), 3) { Haptics.play(Haptic.CLICK); done { onInsertImage() } },
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    libs.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { c -> LibraryCard(c, Modifier.weight(1f).fillMaxHeight()) }
                        }
                    }
                }
            } else app.maket.ui.components.SegmentedGroup(topDivider = false) {
                item { app.maket.ui.components.SegmentedItem(tr("Components", "Компоненты"), supporting = tr("Material 3 and iOS 26", "Material 3 и iOS 26"), icon = MaketIcons.Components, onClick = { Haptics.play(Haptic.CLICK); openLibrary(0) }, trailing = chevron) }
                item { app.maket.ui.components.SegmentedItem(tr("Icons", "Иконки"), supporting = tr("Material Symbols and iOS-style", "Material Symbols и в стиле iOS"), icon = MaketIcons.Icons, onClick = { Haptics.play(Haptic.CLICK); openLibrary(2) }, trailing = chevron) }
                item { app.maket.ui.components.SegmentedItem(tr("Shapes", "Фигуры"), supporting = tr("Ready-made shapes and arrows", "Готовые фигуры и стрелки"), icon = MaketIcons.Star, onClick = { Haptics.play(Haptic.CLICK); openLibrary(1) }, trailing = chevron) }
                item { app.maket.ui.components.SegmentedItem(tr("Image", "Изображение"), supporting = tr("From your photos or files", "Из галереи или файлов"), icon = androidx.compose.material.icons.Icons.Outlined.Image, onClick = { Haptics.play(Haptic.CLICK); done { onInsertImage() } }, trailing = chevron) }
            }
            // Basic elements: eight equal cards, two to a row (full names)
            Section(tr("Elements", "Элементы"), divider = !e)
            val entries: List<Triple<ImageVector, String, () -> Unit>> = listOf(
                Triple(MaketIcons.Text, tr("Text", "Текст")) { done { state.createText(center()) } },
                Triple(MaketIcons.Frame, tr("Frame", "Фрейм")) { done { state.createAt(center(), Tool.FRAME) } },
                Triple(MaketIcons.Rectangle, Tool.RECT.label) { done { state.createAt(center(), Tool.RECT) } },
                Triple(MaketIcons.Ellipse, Tool.ELLIPSE.label) { done { state.createAt(center(), Tool.ELLIPSE) } },
                Triple(MaketIcons.Line, Tool.LINE.label) { done { state.createAt(center(), Tool.LINE) } },
                Triple(MaketIcons.Arrow, Tool.ARROW.label) { done { state.createAt(center(), Tool.ARROW) } },
                Triple(MaketIcons.Polygon, Tool.POLYGON.label) { done { state.createAt(center(), Tool.POLYGON) } },
                Triple(MaketIcons.Star, Tool.STAR.label) { done { state.createAt(center(), Tool.STAR) } },
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.chunked(2).forEachIndexed { r, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { k, (icon, label, action) -> InsertTile(icon, label, r * 2 + k, Modifier.weight(1f), action) }
                    }
                }
            }
            // Frames: device group (filter chips), then its sizes as list rows
            Section(tr("Frames", "Фреймы"), divider = !e)
            var group by remember { mutableStateOf(app.maket.model.PresetGroup.PHONE) }
            val groups = app.maket.model.PresetGroup.entries
            // The chip row runs to the sheet's edges (out of the 16 dp page margin) and starts 16 dp in, so chips
            // scroll out at the edge of the sheet instead of being cut at the margin
            LazyRow(
                modifier = Modifier
                    .layout { m, c ->
                        val extra = 16.dp.roundToPx()
                        val p = m.measure(c.copy(minWidth = 0, maxWidth = c.maxWidth + extra * 2))
                        layout(c.maxWidth, p.height) { p.place(-extra, 0) }
                    }
                    .fadingEdges(horizontal = true, start = 12.dp, end = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            ) {
                items(groups, key = { it.name }) { g ->
                    app.maket.ui.components.TonalChip(group == g, { group = g; Haptics.play(Haptic.TICK) }, label = { Text(g.title()) })
                }
            }
            Spacer(Modifier.height(8.dp))
            val presets = FramePresets.filter { it.group == group }
            androidx.compose.animation.AnimatedContent(
                group,
                transitionSpec = {
                    androidx.compose.animation.fadeIn(Motion.effects()).togetherWith(androidx.compose.animation.fadeOut(Motion.fastEffects()))
                        .using(androidx.compose.animation.SizeTransform(clip = false) { _, _ -> Motion.intSizeSpatial })
                },
                label = "presets",
            ) { _ ->
                app.maket.ui.components.SegmentedGroup(topDivider = false) {
                    presets.forEach { p ->
                        item {
                            app.maket.ui.components.SegmentedItem(
                                p.title(),
                                onClick = { Haptics.play(Haptic.CLICK); done { state.insertPresetFrame(p.w, p.h, p.title()) } },
                                trailing = { Text("${fmt(p.w)} × ${fmt(p.h)}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) },
                            )
                        }
                    }
                }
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
