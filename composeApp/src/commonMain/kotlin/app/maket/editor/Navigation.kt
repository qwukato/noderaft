package app.maket.editor

import app.maket.ui.components.onRightClick
import androidx.compose.material.icons.outlined.UploadFile
import app.maket.model.title
import androidx.compose.material.icons.outlined.ContentPaste
import app.maket.model.normalized
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.indication
import app.maket.ui.components.fadingEdges
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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

@Composable
private fun InsertTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(interactionSource = interaction, indication = null, onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.pressScale(interaction, 0.9f).size(64.dp, 56.dp).clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceContainerHighest)
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(26.dp), tint = colors.onSurface)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Big entry into the component library (M3 / M3 Expressive components, shapes, icons). */
@Composable
private fun LibraryEntry(icon: ImageVector, title: String, subtitle: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color, shape: RoundedCornerShape, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction, 0.96f)
            .clip(shape)
            .background(container)
            .combinedClickable(interactionSource = interaction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(16.dp),
    ) {
        Icon(icon, null, Modifier.size(28.dp), tint = content)
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PresetCard(p: FramePreset, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(128.dp)
            .pressScale(interaction, 0.95f)
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceContainerHigh)
            .combinedClickable(interactionSource = interaction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(12.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.Center) {
            val k = min(92f / p.w, 80f / p.h)
            val w = (p.w * k).dp
            val h = (p.h * k).dp
            val corner = if (p.group == app.maket.model.PresetGroup.PHONE) 8.dp else 4.dp
            Box(
                Modifier
                    .size(w, h)
                    .clip(RoundedCornerShape(corner))
                    .background(colors.outlineVariant)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(corner - 2.dp))
                    .background(colors.surface)
            ) {
                // A little content sketch so the size reads at a glance
                Column(Modifier.padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.fillMaxWidth(0.5f).height(3.dp).clip(CircleShape).background(colors.primary))
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(3.dp)).background(colors.secondaryContainer))
                    Box(Modifier.fillMaxWidth(0.8f).height(3.dp).clip(CircleShape).background(colors.outlineVariant))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val t = p.title()
        Text(t, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (t.length > 14) 13.sp else 14.sp)
        Text("${fmt(p.w)} × ${fmt(p.h)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** Insert panel behind the toolbar FAB: library, frames by device, elements and pages. */
@Composable
fun InsertSheet(state: EditorState, onInsertImage: () -> Unit, onImportSvg: () -> Unit = {}, onPasteSvg: () -> Unit = {}, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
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
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.6f) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(tr("Add", "Добавить"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp, top = 4.dp, bottom = 16.dp))
            // Libraries: one grouped list (M3 Expressive), each row says what is inside
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AddRow(MaketIcons.Components, tr("Components", "Компоненты"), tr("Material 3 and iOS 26", "Material 3 и iOS 26"), colors.primaryContainer, colors.onPrimaryContainer, AddPos.FIRST) { openLibrary(0) }
                AddRow(MaketIcons.Icons, tr("Icons", "Иконки"), tr("Material Symbols and iOS-style", "Material Symbols и в стиле iOS"), colors.secondaryContainer, colors.onSecondaryContainer, AddPos.MIDDLE) { openLibrary(2) }
                AddRow(MaketIcons.Star, tr("Shapes", "Фигуры"), tr("Ready-made shapes and arrows", "Готовые фигуры и стрелки"), colors.tertiaryContainer, colors.onTertiaryContainer, AddPos.MIDDLE) { openLibrary(1) }
                AddRow(androidx.compose.material.icons.Icons.Outlined.Image, tr("Image", "Изображение"), tr("From your photos or files", "Из галереи или файлов"), colors.surfaceContainerHighest, colors.onSurface, AddPos.LAST) { done { onInsertImage() } }
            }
            // Basic elements: a tidy 4-column grid
            Section(tr("Elements", "Элементы"))
            val entries: List<Triple<ImageVector, String, () -> Unit>> = listOf(
                Triple(MaketIcons.Text, tr("Text", "Текст")) { done { state.createText(center()) } },
                Triple(MaketIcons.Frame, tr("Frame", "Фрейм")) { done { state.createAt(center(), Tool.FRAME) } },
                Triple(MaketIcons.Rectangle, Tool.RECT.shortLabel) { done { state.createAt(center(), Tool.RECT) } },
                Triple(MaketIcons.Ellipse, Tool.ELLIPSE.shortLabel) { done { state.createAt(center(), Tool.ELLIPSE) } },
                Triple(MaketIcons.Line, Tool.LINE.shortLabel) { done { state.createAt(center(), Tool.LINE) } },
                Triple(MaketIcons.Arrow, Tool.ARROW.shortLabel) { done { state.createAt(center(), Tool.ARROW) } },
                Triple(MaketIcons.Polygon, Tool.POLYGON.shortLabel) { done { state.createAt(center(), Tool.POLYGON) } },
                Triple(MaketIcons.Star, Tool.STAR.shortLabel) { done { state.createAt(center(), Tool.STAR) } },
            )
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { (icon, label, action) -> InsertTile(icon, label, Modifier.weight(1f), action) }
                    }
                }
            }
            // Frames: device group, then its sizes
            Section(tr("Frames", "Фреймы"))
            var group by remember { mutableStateOf(app.maket.model.PresetGroup.PHONE) }
            val groups = app.maket.model.PresetGroup.entries
            LazyRow(
                modifier = Modifier.fadingEdges(horizontal = true, start = 12.dp, end = 28.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(groups, key = { it.name }) { g ->
                    app.maket.ui.components.TonalChip(group == g, { group = g; Haptics.play(Haptic.TICK) }, label = { Text(g.title()) })
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(
                modifier = Modifier.fadingEdges(horizontal = true, start = 12.dp, end = 28.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(FramePresets.filter { it.group == group }, key = { it.name }) { p ->
                    PresetCard(p) { done { state.insertPresetFrame(p.w, p.h, p.title()) } }
                }
            }
            // Import and page actions, as one more grouped list
            Section(tr("More", "Ещё"))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AddRow(androidx.compose.material.icons.Icons.Outlined.UploadFile, tr("SVG file", "SVG-файл"), tr("Imported as editable layers", "Станет редактируемыми слоями"), colors.surfaceContainerHighest, colors.onSurface, AddPos.FIRST) { done { onImportSvg() } }
                AddRow(androidx.compose.material.icons.Icons.Outlined.ContentPaste, tr("Paste SVG", "Вставить SVG"), tr("Code copied from Figma or an icon site", "Код из Figma или с сайта иконок"), colors.surfaceContainerHighest, colors.onSurface, AddPos.MIDDLE) { done { onPasteSvg() } }
                AddRow(androidx.compose.material.icons.Icons.Outlined.PostAdd, tr("New page", "Новая страница"), null, colors.surfaceContainerHighest, colors.onSurface, AddPos.LAST) { done { state.addPage() } }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private enum class AddPos { FIRST, MIDDLE, LAST }

/** A row of a grouped list (M3 Expressive): rounded ends on the group, a tonal icon badge, title, a line of detail. */
@Composable
private fun AddRow(icon: ImageVector, title: String, supporting: String?, badge: androidx.compose.ui.graphics.Color, onBadge: androidx.compose.ui.graphics.Color, pos: AddPos, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val big = 24.dp
    val small = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (pos == AddPos.FIRST) big else small, topEnd = if (pos == AddPos.FIRST) big else small,
        bottomStart = if (pos == AddPos.LAST) big else small, bottomEnd = if (pos == AddPos.LAST) big else small,
    )
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(colors.surfaceContainer)
            .combinedClickable(interactionSource = interaction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(badge), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = onBadge)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
    }
}




/** One library entry: tonal icon badge, title, a line of description and a chevron. */
@Composable
private fun LibraryRow(icon: ImageVector, title: String, supporting: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    app.maket.ui.components.SegmentedItem(
        title, supporting = supporting,
        leading = {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(container), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), tint = content)
            }
        },
        trailing = { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = { Haptics.play(Haptic.CLICK); onClick() },
    )
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, top = 24.dp, bottom = 10.dp),
    )
}
