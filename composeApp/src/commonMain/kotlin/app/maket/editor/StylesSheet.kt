package app.maket.editor

import app.maket.ui.components.onRightClick

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import app.maket.ui.components.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.GradientStop
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.StrokeStyle
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.pressScale
import app.maket.ui.tr

/** A ready-made look: everything a layer can wear at once (paint, strokes, effects, corners, type). */
class StyleLook(val key: String, val title: () -> String, val look: Node)

private fun look(
    fills: List<Fill> = emptyList(), strokes: List<StrokeStyle> = emptyList(), effects: List<Effect> = emptyList(),
    r: Float = 20f, text: Boolean = false, size: Float = 16f, weight: Int = 400, spacing: Float = 0f, case: Int = 0,
) = Node(
    "look", if (text) NodeType.TEXT else NodeType.RECT, "look", cornerRadius = r,
    fills = fills, strokes = strokes, effects = effects, fontSize = size, fontWeight = weight, letterSpacing = spacing, textCase = case,
)

private fun grad(vararg c: Long, type: FillType = FillType.LINEAR, angle: Float = 45f) =
    Fill(c.first(), type = type, angle = angle, stops = c.mapIndexed { i, v -> GradientStop(i / (c.size - 1f), v) })

val BuiltInStyles: List<StyleLook> = listOf(
    StyleLook("card", { tr("M3 card", "Карточка M3") }, look(listOf(Fill(0xFFF7F2FA)), r = 16f, effects = listOf(
        Effect(color = 0x26000000, y = 1f, blur = 3f), Effect(color = 0x1A000000, y = 1f, blur = 2f),
    ))),
    StyleLook("button", { tr("Filled button", "Кнопка") }, look(listOf(Fill(0xFF6750A4)), r = 999f)),
    StyleLook("sunset", { tr("Sunset", "Закат") }, look(listOf(grad(0xFFFFB86B, 0xFFFF6E7F, 0xFFB15CFF)), r = 28f)),
    StyleLook("ocean", { tr("Ocean", "Океан") }, look(listOf(grad(0xFF6FE7F7, 0xFF3D7BFF, 0xFF4A2BCC, angle = 120f)), r = 28f)),
    StyleLook("holo", { tr("Hologram", "Голограмма") }, look(listOf(grad(0xFFFF9AE6, 0xFF9AD8FF, 0xFFB9FFB0, 0xFFFFF59A, 0xFFFF9AE6, type = FillType.ANGULAR)), r = 28f)),
    StyleLook("glass", { tr("Glass", "Стекло") }, look(
        listOf(Fill(0x4DFFFFFF)), listOf(StrokeStyle(0x80FFFFFF, 1.5f, align = 1)),
        listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 24f), Effect(color = 0x1F000000, y = 8f, blur = 24f)), r = 24f,
    )),
    StyleLook("neon", { tr("Neon", "Неон") }, look(
        listOf(Fill(0xFF1D1B20)), listOf(StrokeStyle(0xFFFF4FD8, 2f, align = 1)),
        listOf(Effect(color = 0xCCFF4FD8, y = 0f, blur = 24f), Effect(EffectType.INNER_SHADOW, color = 0x66FF4FD8, y = 0f, blur = 12f)), r = 20f,
    )),
    StyleLook("soft", { tr("Soft shadow", "Мягкая тень") }, look(listOf(Fill(0xFFFFFFFF)), effects = listOf(Effect(color = 0x24000000, y = 16f, blur = 40f, spread = -8f)), r = 24f)),
    StyleLook("outline", { tr("Outline", "Контур") }, look(strokes = listOf(StrokeStyle(0xFF1D1B20, 2f, align = 1)), r = 16f)),
    StyleLook("dashed", { tr("Dashed", "Пунктир") }, look(strokes = listOf(StrokeStyle(0xFF6750A4, 2f, align = 1, dash = 8f, gap = 6f, cap = 1)), r = 16f)),
    StyleLook("paper", { tr("Paper", "Бумага") }, look(listOf(Fill(0xFFFBF5E8)), effects = listOf(
        Effect(EffectType.NOISE, color = 0x26000000, size = 1f, density = 0.5f), Effect(color = 0x1F5D4037, y = 2f, blur = 6f),
    ), r = 6f)),
    StyleLook("metal", { tr("Metal", "Металл") }, look(listOf(grad(0xFFE6E6E9, 0xFF9C9CA3, 0xFFF4F4F6, 0xFF7B7B83, angle = 90f)), listOf(StrokeStyle(0x66FFFFFF, 1f, align = 1)), r = 20f)),
    StyleLook("display", { tr("Display headline", "Крупный заголовок") }, look(listOf(Fill(0xFF1D1B20)), text = true, size = 57f, weight = 800, spacing = -1f)),
    StyleLook("title", { tr("Title", "Заголовок") }, look(listOf(Fill(0xFF1D1B20)), text = true, size = 28f, weight = 600)),
    StyleLook("label", { tr("Label caps", "Подпись капсом") }, look(listOf(Fill(0xFF6750A4)), text = true, size = 12f, weight = 700, spacing = 1.5f, case = 1)),
    StyleLook("gradient-text", { tr("Gradient type", "Градиентный текст") }, look(listOf(grad(0xFFFF6E7F, 0xFFB15CFF, angle = 0f)), text = true, size = 40f, weight = 800)),
)

/** Figma-like styles: save the selection's look and put it on anything in one tap; ready-made looks below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StylesSheet(state: EditorState, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<app.maket.model.SavedStyle?>(null) }
    val hasSelection = state.selection.isNotEmpty()
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Styles", "Стили"), style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (hasSelection) tr("Tap a style to put it on the selection.", "Нажмите на стиль, чтобы применить его к выделенному.")
                    else tr("Select a layer to apply or save a style.", "Выделите слой, чтобы применить или сохранить стиль."),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
            }
        }
        // Share this file's and the library's styles (with palettes) as one pack, or bring one in
        var packMsg by remember { mutableStateOf<String?>(null) }
        androidx.compose.runtime.LaunchedEffect(Unit) { StyleLibrary.ensure() }
        Text(
            tr("Share · copy code · open file · paste code", "Поделиться · копировать код · открыть файл · вставить код"),
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
        )
        PresetShareRow(
            pack = { PaletteStore.ensure(); PresetPack(name = state.document.name + tr(" presets", " — пресеты"), styles = (state.document.styles + StyleLibrary.styles).distinctBy { it.name to it.look }, palettes = PaletteStore.palettes.filter { it.colors.isNotEmpty() }) },
            onDone = { packMsg = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        androidx.compose.animation.AnimatedVisibility(packMsg != null) {
            Text(packMsg ?: "", style = MaterialTheme.typography.bodySmall, color = colors.primary, modifier = Modifier.padding(horizontal = 24.dp))
        }
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "save") {
                FilledTonalButton(onClick = { naming = true }, enabled = hasSelection, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Save the selection's style", "Сохранить стиль выделенного"))
                }
            }
            val mine = state.document.styles
            if (mine.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "mineTitle") { SheetLabel(tr("This file", "В этом файле")) }
                items(mine, key = { it.id }) { st ->
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        StyleTile(st.name, st.look, enabled = hasSelection, onLongClick = { menu = true }) { state.applyLook(st.look) }
                        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                            DropdownMenuItem(text = { Text(tr("Rename", "Переименовать")) }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; renaming = st })
                            DropdownMenuItem(
                                text = { Text(tr("Add to library (all files)", "В библиотеку (для всех файлов)")) },
                                leadingIcon = { Icon(Icons.Outlined.Bookmarks, null) },
                                onClick = {
                                    menu = false
                                    state.toast(if (StyleLibrary.addAll(listOf(st)) > 0) tr("Added to the library", "Добавлено в библиотеку") else tr("Already in the library", "Уже в библиотеке"))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(tr("Delete", "Удалить"), color = colors.error) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = colors.error) },
                                onClick = { menu = false; state.deleteStyle(st.id) },
                            )
                        }
                    }
                }
            }
            val lib = StyleLibrary.styles.toList()
            if (lib.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "libTitle") { SheetLabel(tr("Library · all files", "Библиотека · все файлы")) }
                items(lib, key = { "lib" + it.id }) { st ->
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        StyleTile(st.name, st.look, enabled = hasSelection, onLongClick = { menu = true }) { state.applyLook(st.look) }
                        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                            DropdownMenuItem(
                                text = { Text(tr("Copy into this file", "Скопировать в этот файл")) },
                                leadingIcon = { Icon(Icons.Outlined.Bookmarks, null) },
                                onClick = {
                                    menu = false
                                    if (state.document.styles.none { it.name == st.name && it.look == st.look })
                                        state.document = state.document.copy(styles = state.document.styles + st.copy(id = app.maket.model.newId()))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(tr("Remove from library", "Убрать из библиотеки"), color = colors.error) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = colors.error) },
                                onClick = { menu = false; StyleLibrary.remove(st.id) },
                            )
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "builtinTitle") { SheetLabel(tr("Ready-made", "Готовые")) }
            items(BuiltInStyles, key = { it.key }) { st ->
                StyleTile(st.title(), st.look, enabled = hasSelection) { state.applyLook(st.look) }
            }
        }
    }
    if (naming) {
        app.maket.ui.components.RenameDialog(
            tr("New style", "Новый стиль"),
            state.selectedNodes.firstOrNull()?.name ?: tr("Style", "Стиль"),
            onConfirm = { state.saveStyle(it); naming = false },
            onDismiss = { naming = false },
        )
    }
    renaming?.let { st ->
        app.maket.ui.components.RenameDialog(
            tr("Rename style", "Переименовать стиль"), st.name,
            onConfirm = { state.renameStyle(st.id, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp))
}

/** A look shown on a sample: a rounded square, or "Aa" for type styles. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StyleTile(title: String, look: Node, enabled: Boolean, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val cache = remember { ImageCache() }
    val interaction = remember { MutableInteractionSource() }
    val dark = look.type == NodeType.RECT && look.fills.firstOrNull()?.color == 0xFF1D1B20
    val glass = look.effects.any { it.type == EffectType.BACKGROUND_BLUR }
    val nodes = remember(look) {
        val sample = if (look.type == NodeType.TEXT) {
            look.copy(id = "s", x = 8f, y = 22f, w = 76f, h = 48f, text = "Aa", fontSize = 36f, textAlign = app.maket.model.TextAlignment.CENTER, autoWidth = false)
        } else look.copy(id = "s", x = 18f, y = 18f, w = 56f, h = 56f, cornerRadius = look.cornerRadius.coerceAtMost(28f).let { if (look.cornerRadius >= 999f) 28f else it * 0.8f })
        val blobs = if (glass) listOf(
            Node("b1", NodeType.ELLIPSE, "b1", null, 6f, 8f, 46f, 46f, fills = listOf(Fill(0xFF6750A4))),
            Node("b2", NodeType.ELLIPSE, "b2", null, 44f, 40f, 42f, 42f, fills = listOf(Fill(0xFFFF8FB1))),
        ) else emptyList()
        blobs + sample
    }
    Column(
        Modifier
            .pressScale(interaction, 0.95f)
            .clip(app.maket.ui.theme.rounded(20.dp))
            .background(colors.surfaceContainer)
            .then(if (onLongClick != null) Modifier.onRightClick { onLongClick() } else Modifier)
                .combinedClickable(
                interactionSource = interaction, indication = ripple(),
                onLongClick = onLongClick?.let { l -> { Haptics.play(Haptic.LONG_PRESS); l() } },
                onClick = {
                    if (enabled) { Haptics.play(Haptic.CLICK); onClick() } else Haptics.play(Haptic.TICK)
                },
            )
            .padding(6.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(if (dark) Color(0xFF2B2930) else Color(0xFFF3EDF7))) {
            val k = size.width / 92f
            val tree = buildTree(nodes)
            val env = RenderEnv(measurer, emptyMap(), cache, background = Color(0xFFF3EDF7), pixelScale = k)
            scale(k, k, Offset.Zero) { drawNodes(nodes, tree, env) }
        }
        Text(
            title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
        )
    }
}
