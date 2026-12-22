// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import app.maket.ui.components.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.allEffects
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.pressScale
import app.maket.ui.tr

enum class PresetCategory {
    ELEVATION, SHADOWS, GLOW, GLASS, NEUMORPHIC, INNER, BLUR, TEXTURE;

    val title: String
        get() = when (this) {
            ELEVATION -> tr("Elevation", "Уровни M3")
            SHADOWS -> tr("Shadows", "Тени")
            GLOW -> tr("Glow & light", "Свечение")
            GLASS -> tr("Glass", "Стекло")
            NEUMORPHIC -> tr("Soft UI", "Мягкий UI")
            INNER -> tr("Inner & bevel", "Внутренние")
            BLUR -> tr("Blur", "Размытие")
            TEXTURE -> tr("Texture", "Текстура")
        }
}

/** A ready-made stack of effects; [glassFill] turns an opaque fill see-through so glass reads. */
class EffectPreset(
    val key: String,
    val category: PresetCategory,
    val title: () -> String,
    val effects: List<Effect>,
    val glassFill: Long? = null,
)

private fun drop(c: Long, x: Float, y: Float, b: Float, s: Float = 0f) = Effect(EffectType.DROP_SHADOW, color = c, x = x, y = y, blur = b, spread = s)
private fun inner(c: Long, x: Float, y: Float, b: Float, s: Float = 0f) = Effect(EffectType.INNER_SHADOW, color = c, x = x, y = y, blur = b, spread = s)
private fun layer(b: Float) = Effect(EffectType.LAYER_BLUR, blur = b)
private fun backdrop(b: Float) = Effect(EffectType.BACKGROUND_BLUR, blur = b)
private fun noise(c: Long, size: Float, d: Float) = Effect(EffectType.NOISE, color = c, size = size, density = d)
private fun liquid(frost: Float = 4f, refraction: Float = 80f, depth: Float = 20f, dispersion: Float = 50f, light: Float = 80f, splay: Float = 0f) =
    Effect(EffectType.GLASS, blur = frost, refraction = refraction, depth = depth, dispersion = dispersion, light = light, splay = splay)

private fun p(key: String, cat: PresetCategory, en: String, ru: String, vararg fx: Effect, glass: Long? = null) =
    EffectPreset(key, cat, { tr(en, ru) }, fx.map { it.copy(preset = key) }, glass)

val EffectPresets: List<EffectPreset> = listOf(
    // Material elevation (two shadows each, like the M3 tokens)
    p("lvl1", PresetCategory.ELEVATION, "Level 1", "Уровень 1", drop(0x26000000, 0f, 1f, 3f, 1f), drop(0x4D000000, 0f, 1f, 2f)),
    p("lvl2", PresetCategory.ELEVATION, "Level 2", "Уровень 2", drop(0x26000000, 0f, 2f, 6f, 2f), drop(0x4D000000, 0f, 1f, 2f)),
    p("lvl3", PresetCategory.ELEVATION, "Level 3", "Уровень 3", drop(0x26000000, 0f, 4f, 8f, 3f), drop(0x4D000000, 0f, 1f, 3f)),
    p("lvl4", PresetCategory.ELEVATION, "Level 4", "Уровень 4", drop(0x26000000, 0f, 6f, 10f, 4f), drop(0x4D000000, 0f, 2f, 3f)),
    p("lvl5", PresetCategory.ELEVATION, "Level 5", "Уровень 5", drop(0x26000000, 0f, 8f, 12f, 6f), drop(0x4D000000, 0f, 4f, 4f)),
    // Shadows
    p("soft", PresetCategory.SHADOWS, "Soft", "Мягкая", drop(0x1F000000, 0f, 8f, 24f)),
    p("ambient", PresetCategory.SHADOWS, "Ambient", "Рассеянная", drop(0x26000000, 0f, 0f, 32f)),
    p("floating", PresetCategory.SHADOWS, "Floating", "Парящая", drop(0x29000000, 0f, 24f, 48f, -8f)),
    p("lifted", PresetCategory.SHADOWS, "Lifted", "Приподнятая", drop(0x33000000, 0f, 12f, 16f, -6f), drop(0x14000000, 0f, 2f, 4f)),
    p("layered", PresetCategory.SHADOWS, "Layered", "Многослойная", drop(0x0F000000, 0f, 1f, 1f), drop(0x0F000000, 0f, 4f, 4f), drop(0x0F000000, 0f, 12f, 16f), drop(0x0F000000, 0f, 32f, 48f)),
    p("crisp", PresetCategory.SHADOWS, "Crisp", "Чёткая", drop(0x33000000, 0f, 2f, 0f)),
    p("long", PresetCategory.SHADOWS, "Long", "Длинная", drop(0x1F000000, 8f, 8f, 0f), drop(0x14000000, 16f, 16f, 0f), drop(0x0A000000, 24f, 24f, 0f)),
    p("retro", PresetCategory.SHADOWS, "Retro offset", "Ретро", drop(0xFF1D1B20, 6f, 6f, 0f)),
    p("colored", PresetCategory.SHADOWS, "Tinted", "Цветная", drop(0x666750A4, 0f, 12f, 24f, -4f)),
    // Glow
    p("glow-primary", PresetCategory.GLOW, "Lavender glow", "Лавандовое", drop(0x996750A4, 0f, 0f, 24f)),
    p("neon-pink", PresetCategory.GLOW, "Pink neon", "Розовый неон", drop(0xCCFF4FA3, 0f, 0f, 16f), drop(0xFFFF4FA3, 0f, 0f, 4f)),
    p("neon-blue", PresetCategory.GLOW, "Blue neon", "Синий неон", drop(0xCC2F8CFF, 0f, 0f, 16f), drop(0xFF2F8CFF, 0f, 0f, 4f)),
    p("neon-green", PresetCategory.GLOW, "Acid neon", "Кислотный неон", drop(0xCC39FF88, 0f, 0f, 18f), drop(0xFF39FF88, 0f, 0f, 4f)),
    p("halo", PresetCategory.GLOW, "Warm halo", "Тёплый ореол", drop(0x66FFB74D, 0f, 0f, 40f, 4f)),
    p("inner-light", PresetCategory.GLOW, "Inner light", "Внутренний свет", inner(0x99FFFFFF, 0f, 0f, 16f)),
    p("rim", PresetCategory.GLOW, "Rim light", "Контурный свет", inner(0xB3FFFFFF, 0f, 1f, 0f), drop(0x1F000000, 0f, 4f, 12f)),
    // Glass
    p("liquid-glass", PresetCategory.GLASS, "Liquid glass", "Жидкое стекло", liquid(), drop(0x1F000000, 0f, 8f, 24f), glass = 0x14FFFFFF),
    p("liquid-clear", PresetCategory.GLASS, "Liquid clear", "Жидкое прозрачное", liquid(frost = 0f, refraction = 100f, depth = 24f, dispersion = 60f), glass = 0x00FFFFFF),
    p("liquid-lens", PresetCategory.GLASS, "Lens", "Линза", liquid(frost = 0f, refraction = 100f, depth = 24f, splay = 100f, dispersion = 40f), drop(0x26000000, 0f, 6f, 18f), glass = 0x00FFFFFF),
    p("liquid-dark", PresetCategory.GLASS, "Liquid dark", "Жидкое тёмное", liquid(frost = 12f, light = 60f), drop(0x33000000, 0f, 10f, 28f), glass = 0x4D1D1B20),
    p("frosted", PresetCategory.GLASS, "Frosted", "Матовое", backdrop(24f), inner(0x66FFFFFF, 0f, 1f, 0f), drop(0x14000000, 0f, 8f, 24f), glass = 0x59FFFFFF),
    p("clear-glass", PresetCategory.GLASS, "Clear glass", "Прозрачное", backdrop(10f), inner(0x40FFFFFF, 0f, 0f, 12f), glass = 0x26FFFFFF),
    p("dark-glass", PresetCategory.GLASS, "Dark glass", "Тёмное", backdrop(30f), inner(0x26FFFFFF, 0f, 1f, 0f), drop(0x33000000, 0f, 12f, 32f), glass = 0x661D1B20),
    p("acrylic", PresetCategory.GLASS, "Acrylic", "Акрил", backdrop(40f), noise(0x1A000000, 1f, 0.5f), inner(0x4DFFFFFF, 0f, 1f, 0f), glass = 0x73F7F2FA),
    p("tinted-glass", PresetCategory.GLASS, "Tinted glass", "Тонированное", backdrop(20f), inner(0x66FFFFFF, 0f, 1f, 0f), glass = 0x596750A4),
    // Soft UI
    p("raised", PresetCategory.NEUMORPHIC, "Raised", "Выпуклый", drop(0xFFFFFFFF, -6f, -6f, 16f), drop(0x33000000, 6f, 6f, 16f)),
    p("pressed", PresetCategory.NEUMORPHIC, "Pressed", "Вдавленный", inner(0xCCFFFFFF, -4f, -4f, 8f), inner(0x33000000, 4f, 4f, 8f)),
    p("pillow", PresetCategory.NEUMORPHIC, "Pillow", "Подушка", inner(0x80FFFFFF, 0f, 4f, 8f), inner(0x26000000, 0f, -4f, 8f), drop(0x1F000000, 0f, 6f, 14f)),
    // Inner & bevel
    p("inner-soft", PresetCategory.INNER, "Inner soft", "Мягкая внутри", inner(0x40000000, 0f, 2f, 6f)),
    p("inset-deep", PresetCategory.INNER, "Deep inset", "Глубокая вставка", inner(0x66000000, 0f, 4f, 12f, 2f)),
    p("bevel", PresetCategory.INNER, "Bevel", "Фаска", inner(0xB3FFFFFF, 0f, 2f, 0f), inner(0x33000000, 0f, -2f, 0f)),
    p("engraved", PresetCategory.INNER, "Engraved", "Гравировка", inner(0x59000000, 0f, 1f, 2f), drop(0x80FFFFFF, 0f, 1f, 0f)),
    // Blur
    p("soft-focus", PresetCategory.BLUR, "Soft focus", "Мягкий фокус", layer(2f)),
    p("dreamy", PresetCategory.BLUR, "Dreamy", "Мечтательный", layer(4f), drop(0x406750A4, 0f, 0f, 24f)),
    p("out-of-focus", PresetCategory.BLUR, "Out of focus", "Не в фокусе", layer(10f)),
    p("heavy-blur", PresetCategory.BLUR, "Heavy", "Сильное", layer(24f)),
    // Texture
    p("grain", PresetCategory.TEXTURE, "Film grain", "Плёночное зерно", noise(0x33000000, 1f, 0.45f)),
    p("fine", PresetCategory.TEXTURE, "Fine noise", "Мелкий шум", noise(0x1A000000, 0.5f, 0.6f)),
    p("sand", PresetCategory.TEXTURE, "Sand", "Песок", noise(0x40000000, 2f, 0.35f)),
    p("paper", PresetCategory.TEXTURE, "Paper", "Бумага", noise(0x40FFFFFF, 1f, 0.5f), inner(0x14000000, 0f, 0f, 24f)),
    p("dots", PresetCategory.TEXTURE, "Coarse dots", "Крупная точка", noise(0x26000000, 4f, 0.2f)),
)

/** Ready-made looks currently on the layer, in the order they were added. */
fun Node.appliedPresets(): List<String> = allEffects().mapNotNull { it.preset }.distinct()

/**
 * Looks stack like layers of a recipe: tapping one adds its effects on top of what's there, tapping it again takes
 * exactly those effects off. Only one layer blur and one background blur make sense, so a new one replaces the old.
 */
fun EditorState.toggleEffectPreset(pr: EffectPreset) {
    val on = selectedNodes.firstOrNull()?.appliedPresets()?.contains(pr.key) == true
    updateSelected { n ->
        val current = n.allEffects()
        if (on) {
            n.copy(shadow = null, effects = current.filterNot { it.preset == pr.key })
        } else {
            val single = setOf(EffectType.LAYER_BLUR, EffectType.BACKGROUND_BLUR, EffectType.GLASS)
            val replaces = pr.effects.map { it.type }.filter { it in single }.toSet()
            val kept = current.filterNot { it.type in replaces }
            val fills = if (pr.glassFill != null && n.type != NodeType.TEXT) {
                val base = n.fills.firstOrNull()
                if (base == null || ((base.color ushr 24) and 0xFF) > 0xB0) listOf(Fill(pr.glassFill)) + n.fills.drop(1) else n.fills
            } else n.fills
            n.copy(shadow = null, effects = kept + pr.effects, fills = fills)
        }
    }
    Haptics.play(if (on) Haptic.TICK else Haptic.CONFIRM)
}

/** Takes every ready-made look off (hand-made effects stay). */
fun EditorState.clearEffectPresets() {
    updateSelected { n -> n.copy(shadow = null, effects = n.allEffects().filter { it.preset == null }) }
    Haptics.play(Haptic.TICK)
}

/** Preview: a rounded square with the effects, over colourful blobs so glass and blur read. */
@Composable
fun EffectPresetTile(pr: EffectPreset, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val cache = remember { ImageCache() }
    val interaction = remember { MutableInteractionSource() }
    val nodes = remember(pr.key) {
        val needsBackdrop = pr.category == PresetCategory.GLASS || pr.category == PresetCategory.NEUMORPHIC
        val base = if (pr.category == PresetCategory.NEUMORPHIC) 0xFFE9E3F0 else 0xFFFFFFFF
        val blobs = if (needsBackdrop && pr.category == PresetCategory.GLASS) listOf(
            Node("b1", NodeType.ELLIPSE, "b1", null, 6f, 8f, 46f, 46f, fills = listOf(Fill(0xFF6750A4))),
            Node("b2", NodeType.ELLIPSE, "b2", null, 44f, 40f, 42f, 42f, fills = listOf(Fill(0xFFFF8FB1))),
        ) else emptyList()
        val glow = pr.category == PresetCategory.GLOW && pr.key.startsWith("neon")
        blobs + Node(
            "card", NodeType.RECT, "card", null, 18f, 18f, 56f, 56f, cornerRadius = 16f,
            fills = listOf(Fill(pr.glassFill ?: if (glow) 0xFF1D1B20 else if (pr.category == PresetCategory.TEXTURE || pr.category == PresetCategory.BLUR) 0xFF7965AF else base)),
            effects = pr.effects,
        )
    }
    val bg = if (pr.category == PresetCategory.NEUMORPHIC) Color(0xFFE9E3F0) else if (pr.category == PresetCategory.GLOW && pr.key.startsWith("neon")) Color(0xFF1D1B20) else Color(0xFFF3EDF7)
    Column(
        modifier
            .pressScale(interaction, 0.95f)
            .clip(if (app.maket.ui.theme.isExpressive) RoundedCornerShape(20.dp) else MaterialTheme.shapes.medium)
            .background(if (selected) colors.secondaryContainer else colors.surfaceContainer)
            .combinedClickable(interactionSource = interaction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(6.dp),
    ) {
        Box {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(if (app.maket.ui.theme.isExpressive) 14.dp else 6.dp)).background(bg)) {
                val k = size.width / 92f
                val tree = buildTree(nodes)
                val env = RenderEnv(measurer, emptyMap(), cache, background = bg, pixelScale = k)
                scale(k, k, androidx.compose.ui.geometry.Offset.Zero) {
                    drawNodes(nodes, tree, env)
                }
            }
            // Applied: a check in the corner (looks can be stacked)
            androidx.compose.animation.AnimatedVisibility(
                selected,
                enter = androidx.compose.animation.scaleIn() + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
            ) {
                Box(Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Check, null, Modifier.size(15.dp), tint = colors.onPrimary)
                }
            }
        }
        Text(
            pr.title(), style = MaterialTheme.typography.labelMedium, minLines = 2, maxLines = 2,
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
        )
    }
}

/** Full effect library, grouped by kind. */
@Composable
fun EffectLibrarySheet(state: EditorState, onDismiss: () -> Unit) {
    var cat by remember { mutableStateOf<PresetCategory?>(null) }
    val applied = state.selectedNodes.firstOrNull()?.appliedPresets().orEmpty()
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        app.maket.ui.components.SheetHeading(tr("Effect library", "Библиотека эффектов"), androidx.compose.material.icons.Icons.Outlined.AutoAwesome, shape = app.maket.ui.components.UiShapes.Burst, bottom = 8.dp)
        Text(
            tr("Tap several — looks stack on top of each other. Tap again to take one off.", "Нажимайте несколько — эффекты складываются друг на друга. Нажмите ещё раз, чтобы убрать."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { app.maket.ui.components.TonalChip(cat == null, { cat = null }, label = { Text(tr("All", "Все")) }) }
            items(PresetCategory.entries.size) { i ->
                val c = PresetCategory.entries[i]
                app.maket.ui.components.TonalChip(cat == c, { cat = if (cat == c) null else c }, label = { Text(c.title) })
            }
        }
        val list = EffectPresets.filter { cat == null || it.category == cat }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(list.size, key = { list[it].key }) { i ->
                val pr = list[i]
                EffectPresetTile(pr, pr.key in applied) { state.toggleEffectPreset(pr) }
            }
        }
        // The stack so far, as removable chips, with a way to start over
        androidx.compose.animation.AnimatedVisibility(applied.isNotEmpty()) {
            AppliedLooksBar(state, applied, Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        }
    }
}

/** Chips of the looks on the layer, each with ×, plus "Clear". */
@Composable
fun AppliedLooksBar(state: EditorState, applied: List<String>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(shape = app.maket.ui.theme.rounded(24.dp), color = colors.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(applied.size, key = { applied[it] }) { i ->
                    val pr = EffectPresets.firstOrNull { it.key == applied[i] } ?: return@items
                    androidx.compose.foundation.layout.Row(
                        Modifier.height(32.dp).clip(RoundedCornerShape(10.dp)).background(colors.secondaryContainer)
                            .combinedClickable(onClick = { state.toggleEffectPreset(pr) }).padding(start = 12.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(pr.title(), style = MaterialTheme.typography.labelLarge, color = colors.onSecondaryContainer, maxLines = 1)
                        androidx.compose.foundation.layout.Spacer(Modifier.width(4.dp))
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Close, tr("Remove", "Убрать"), Modifier.size(16.dp), tint = colors.onSecondaryContainer)
                    }
                }
            }
            androidx.compose.material3.TextButton(onClick = { state.clearEffectPresets() }) { Text(tr("Clear", "Сбросить")) }
        }
    }
}
