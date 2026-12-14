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
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.6f) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(tr("Add", "Добавить"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, top = 4.dp, bottom = 12.dp))
            // Libraries: three tonal cards, the main way in
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryCard(MaketIcons.Components, tr("Components", "Компоненты"), colors.primaryContainer, colors.onPrimaryContainer, Modifier.weight(1.25f)) { openLibrary(0) }
                LibraryCard(MaketIcons.Star, tr("Shapes", "Фигуры"), colors.tertiaryContainer, colors.onTertiaryContainer, Modifier.weight(1f)) { openLibrary(1) }
                LibraryCard(MaketIcons.Icons, tr("Icons", "Иконки"), colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f)) { openLibrary(2) }
            }
            // Popular components: small live previews, one tap inserts
            Section(tr("Popular", "Популярное"))
            val popular = remember {
                listOf("btn-filled", "fab-extended", "switch", "m3e-floating-toolbar", "slider", "card-elevated", "navbar", "tf-outlined", "p-chip-filter", "m3e-loading", "progress-circular", "topbar")
                    .mapNotNull { k -> AllLibrary.firstOrNull { it.key == k } }
            }
            LazyRow(
                modifier = Modifier.fadingEdges(horizontal = true, start = 12.dp, end = 28.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(popular, key = { it.key }) { item ->
                    val nodes = remember(item.key, DesignColors.roles) { fitTextNodes(item.build(Offset.Zero).themed(), measurer).normalized() }
                    MiniComponent(item.title(), nodes, measurer) { done { state.insertLibraryItem(item) } }
                }
            }
            // Basic elements: 4 × 2 grid, nothing hidden behind a scroll
            Section(tr("Elements", "Элементы"))
            val tools = listOf(Tool.RECT, Tool.ELLIPSE, Tool.LINE, Tool.ARROW, Tool.POLYGON, Tool.STAR)
            val entries: List<Triple<ImageVector, String, () -> Unit>> =
                listOf<Triple<ImageVector, String, () -> Unit>>(Triple(MaketIcons.Text, tr("Text", "Текст")) { done { state.createText(center()) } }) +
                    tools.take(2).map { t -> Triple(t.icon(), t.shortLabel) { done { state.createAt(center(), t) } } } +
                    listOf<Triple<ImageVector, String, () -> Unit>>(Triple(MaketIcons.Image, tr("Image", "Картинка")) { done { onInsertImage() } }) +
                    tools.drop(2).map { t -> Triple(t.icon(), t.shortLabel) { done { state.createAt(center(), t) } } }
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                entries.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { (icon, label, action) -> InsertTile(icon, label, Modifier.weight(1f), action) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            // Frames
            Section(tr("Frames", "Фреймы"))
            var group by remember { mutableStateOf(app.maket.model.PresetGroup.PHONE) }
            val groups = app.maket.model.PresetGroup.entries
            // Interfaces and graphic formats (social, print) — too many for one connected row, so chips
            LazyRow(
                modifier = Modifier.fadingEdges(horizontal = true, start = 12.dp, end = 28.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(groups, key = { it.name }) { g ->
                    app.maket.ui.components.TonalChip(group == g, { group = g }, label = { Text(g.title()) })
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(
                modifier = Modifier.fadingEdges(horizontal = true, start = 12.dp, end = 28.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(FramePresets.filter { it.group == group }, key = { it.name }) { p ->
                    PresetCard(p) { done { state.insertPresetFrame(p.w, p.h, p.title()) } }
                }
            }
            // SVG: as a file, or code copied from Figma / an icon site — imported as editable layers
            Section(tr("Import", "Импорт"))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShortcutPill(androidx.compose.material.icons.Icons.Outlined.UploadFile, tr("SVG file", "SVG-файл"), colors.tertiaryContainer, colors.onTertiaryContainer, Modifier.weight(1f)) { done { onImportSvg() } }
                ShortcutPill(androidx.compose.material.icons.Icons.Outlined.ContentPaste, tr("Paste SVG", "Вставить SVG"), colors.surfaceContainerHighest, colors.onSurface, Modifier.weight(1f)) { done { onPasteSvg() } }
            }
            Section(tr("Page", "Страница"))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShortcutPill(MaketIcons.Layers, tr("New page", "Новая страница"), colors.surfaceContainerHighest, colors.onSurface, Modifier.weight(1f)) { done { state.addPage() } }
                ShortcutPill(MaketIcons.Size, tr("Fit all", "Показать всё"), colors.surfaceContainerHighest, colors.onSurface, Modifier.weight(1f)) { done { state.zoomToFit() } }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Library entry card: icon badge on top, label below, filled with the library's tonal colour. */
@Composable
private fun LibraryCard(icon: ImageVector, label: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier.pressScale(interaction, 0.96f).height(96.dp).clip(RoundedCornerShape(24.dp)).background(container)
            .combinedClickable(interactionSource = interaction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(content.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = content)
        }
        Text(label, style = MaterialTheme.typography.titleSmall, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Compact component tile: preview on a light card and the name underneath. */
@Composable
private fun MiniComponent(title: String, nodes: List<app.maket.model.Node>, measurer: androidx.compose.ui.text.TextMeasurer, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier.width(112.dp).pressScale(interaction, 0.95f)
            .combinedClickable(interactionSource = interaction, indication = null, onClick = { Haptics.play(Haptic.CLICK); onClick() }),
    ) {
        ComponentPreview(
            nodes, measurer,
            Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(18.dp)).background(androidx.compose.ui.graphics.Color(0xFFF7F2FA)).indication(interaction, ripple()),
        )
        Text(
            title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        )
    }
}

/** Tonal pill shortcut: icon and label, fills its share of a row. */
@Composable
private fun ShortcutPill(icon: ImageVector, label: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(18.dp)).background(container)
            .clickable { Haptics.play(Haptic.CLICK); onClick() }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = content)
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
