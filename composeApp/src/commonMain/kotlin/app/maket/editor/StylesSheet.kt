// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.material.icons.outlined.Palette
import androidx.compose.foundation.horizontalScroll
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
import app.maket.ui.components.DropdownMenuItem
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
class StyleLook(val key: String, val title: () -> String, val look: Node, val cat: StyleCat = StyleCat.SURFACE)

enum class StyleCat(val title: () -> String) {
    SURFACE({ tr("Material", "Material") }),
    GRADIENT({ tr("Gradients", "Градиенты") }),
    GLASS({ tr("Glass", "Стекло") }),
    SHADOW({ tr("Shadows", "Тени") }),
    FX({ tr("Effects", "Эффекты") }),
    PHOTO({ tr("Photo", "Фото") }),
    TEXT({ tr("Type", "Текст") }),
}

private fun look(
    fills: List<Fill> = emptyList(), strokes: List<StrokeStyle> = emptyList(), effects: List<Effect> = emptyList(),
    r: Float = 20f, text: Boolean = false, size: Float = 16f, weight: Int = 400, spacing: Float = 0f, case: Int = 0, lh: Float = 0f,
) = Node(
    "look", if (text) NodeType.TEXT else NodeType.RECT, "look", cornerRadius = r,
    fills = fills, strokes = strokes, effects = effects, fontSize = size, fontWeight = weight, letterSpacing = spacing, textCase = case, lineHeight = lh,
)

private fun grad(vararg c: Long, type: FillType = FillType.LINEAR, angle: Float = 45f) =
    Fill(c.first(), type = type, angle = angle, stops = c.mapIndexed { i, v -> GradientStop(i / (c.size - 1f), v) })

/** M3 elevation as two shadows (key + ambient), levels 1–5. */
private fun elev(level: Int): List<Effect> = when (level) {
    1 -> listOf(Effect(color = 0x4D000000, y = 1f, blur = 2f), Effect(color = 0x26000000, y = 1f, blur = 3f, spread = 1f))
    2 -> listOf(Effect(color = 0x4D000000, y = 1f, blur = 2f), Effect(color = 0x26000000, y = 2f, blur = 6f, spread = 2f))
    3 -> listOf(Effect(color = 0x4D000000, y = 1f, blur = 3f), Effect(color = 0x26000000, y = 4f, blur = 8f, spread = 3f))
    4 -> listOf(Effect(color = 0x4D000000, y = 2f, blur = 3f), Effect(color = 0x26000000, y = 6f, blur = 10f, spread = 4f))
    else -> listOf(Effect(color = 0x4D000000, y = 4f, blur = 4f), Effect(color = 0x26000000, y = 8f, blur = 12f, spread = 6f))
}

private fun st(key: String, en: String, ru: String, cat: StyleCat, look: Node) = StyleLook(key, { tr(en, ru) }, look, cat)

val BuiltInStyles: List<StyleLook> = listOf(
    // Material 3 surfaces and buttons (baseline tokens)
    st("card", "Elevated card", "Приподнятая карточка", StyleCat.SURFACE, look(listOf(Fill(0xFFF7F2FA)), r = 12f, effects = elev(1))),
    st("card-filled", "Filled card", "Заливная карточка", StyleCat.SURFACE, look(listOf(Fill(0xFFE6E0E9)), r = 12f)),
    st("card-outlined", "Outlined card", "Контурная карточка", StyleCat.SURFACE, look(listOf(Fill(0xFFFEF7FF)), listOf(StrokeStyle(0xFFCAC4D0, 1f, align = 1)), r = 12f)),
    st("dialog", "Dialog", "Диалог", StyleCat.SURFACE, look(listOf(Fill(0xFFECE6F0)), r = 28f, effects = elev(3))),
    st("sheet", "Bottom sheet", "Шторка", StyleCat.SURFACE, look(listOf(Fill(0xFFF7F2FA)), r = 28f, effects = elev(1))),
    st("button", "Filled button", "Кнопка", StyleCat.SURFACE, look(listOf(Fill(0xFF6750A4)), r = 999f)),
    st("button-tonal", "Tonal button", "Тональная кнопка", StyleCat.SURFACE, look(listOf(Fill(0xFFE8DEF8)), r = 999f)),
    st("button-outlined", "Outlined button", "Контурная кнопка", StyleCat.SURFACE, look(strokes = listOf(StrokeStyle(0xFF79747E, 1f, align = 1)), r = 999f)),
    st("button-elevated", "Elevated button", "Приподнятая кнопка", StyleCat.SURFACE, look(listOf(Fill(0xFFF7F2FA)), r = 999f, effects = elev(1))),
    st("fab", "FAB", "FAB", StyleCat.SURFACE, look(listOf(Fill(0xFFEADDFF)), r = 16f, effects = elev(3))),
    st("chip", "Chip", "Чип", StyleCat.SURFACE, look(strokes = listOf(StrokeStyle(0xFFCAC4D0, 1f, align = 1)), r = 8f)),
    st("chip-selected", "Selected chip", "Выбранный чип", StyleCat.SURFACE, look(listOf(Fill(0xFFE8DEF8)), r = 8f)),
    st("tertiary", "Tertiary container", "Третичный контейнер", StyleCat.SURFACE, look(listOf(Fill(0xFFFFD8E4)), r = 16f)),
    st("dark-surface", "Dark surface", "Тёмная поверхность", StyleCat.SURFACE, look(listOf(Fill(0xFF211F26)), r = 16f)),
    // Gradients
    st("sunset", "Sunset", "Закат", StyleCat.GRADIENT, look(listOf(grad(0xFFFFB86B, 0xFFFF6E7F, 0xFFB15CFF)), r = 28f)),
    st("ocean", "Ocean", "Океан", StyleCat.GRADIENT, look(listOf(grad(0xFF6FE7F7, 0xFF3D7BFF, 0xFF4A2BCC, angle = 120f)), r = 28f)),
    st("aurora", "Aurora", "Северное сияние", StyleCat.GRADIENT, look(listOf(grad(0xFF0B1E3F, 0xFF1F8A70, 0xFF7CF29C, angle = 160f)), r = 28f)),
    st("peach", "Peach", "Персик", StyleCat.GRADIENT, look(listOf(grad(0xFFFFE1C6, 0xFFFFB4A2, angle = 135f)), r = 28f)),
    st("mint", "Mint", "Мята", StyleCat.GRADIENT, look(listOf(grad(0xFFD4FC79, 0xFF96E6A1, angle = 120f)), r = 28f)),
    st("lavender", "Lavender", "Лаванда", StyleCat.GRADIENT, look(listOf(grad(0xFFEADDFF, 0xFFD0BCFF, 0xFFB69DF8, angle = 150f)), r = 28f)),
    st("candy", "Candy", "Леденец", StyleCat.GRADIENT, look(listOf(grad(0xFFFF9A9E, 0xFFFAD0C4, 0xFFFBC2EB, angle = 90f)), r = 28f)),
    st("fire", "Fire", "Огонь", StyleCat.GRADIENT, look(listOf(grad(0xFFF83600, 0xFFF9D423, angle = 20f)), r = 28f)),
    st("forest", "Forest", "Лес", StyleCat.GRADIENT, look(listOf(grad(0xFF134E5E, 0xFF71B280, angle = 135f)), r = 28f)),
    st("midnight", "Midnight", "Полночь", StyleCat.GRADIENT, look(listOf(grad(0xFF0F2027, 0xFF203A43, 0xFF2C5364, angle = 135f)), r = 28f)),
    st("glow-radial", "Radial glow", "Радиальное свечение", StyleCat.GRADIENT, look(listOf(grad(0xFFFFFFFF, 0xFFD0BCFF, 0xFF6750A4, type = FillType.RADIAL)), r = 28f)),
    st("holo", "Hologram", "Голограмма", StyleCat.GRADIENT, look(listOf(grad(0xFFFF9AE6, 0xFF9AD8FF, 0xFFB9FFB0, 0xFFFFF59A, 0xFFFF9AE6, type = FillType.ANGULAR)), r = 28f)),
    st("metal", "Silver", "Серебро", StyleCat.GRADIENT, look(listOf(grad(0xFFE6E6E9, 0xFF9C9CA3, 0xFFF4F4F6, 0xFF7B7B83, angle = 90f)), listOf(StrokeStyle(0x66FFFFFF, 1f, align = 1)), r = 20f)),
    st("gold", "Gold", "Золото", StyleCat.GRADIENT, look(listOf(grad(0xFFFDE08D, 0xFFC5952E, 0xFFFFF1C1, 0xFFA97A1E, angle = 90f)), listOf(StrokeStyle(0x80FFF4D0, 1f, align = 1)), r = 20f)),
    // Glass
    st("glass", "Frosted glass", "Матовое стекло", StyleCat.GLASS, look(listOf(Fill(0x4DFFFFFF)), listOf(StrokeStyle(0x80FFFFFF, 1.5f, align = 1)),
        listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 24f), Effect(color = 0x1F000000, y = 8f, blur = 24f)), r = 24f)),
    st("glass-dark", "Dark glass", "Тёмное стекло", StyleCat.GLASS, look(listOf(Fill(0x66141218)), listOf(StrokeStyle(0x33FFFFFF, 1f, align = 1)),
        listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 30f)), r = 24f)),
    st("liquid", "Liquid glass", "Жидкое стекло", StyleCat.GLASS, look(listOf(Fill(0x14FFFFFF)), effects = listOf(Effect(EffectType.GLASS, blur = 4f), Effect(color = 0x1A000000, y = 6f, blur = 20f)), r = 999f)),
    st("liquid-clear", "Clear liquid glass", "Прозрачное стекло", StyleCat.GLASS, look(effects = listOf(Effect(EffectType.GLASS, blur = 0f)), r = 28f)),
    // Shadows
    st("soft", "Soft shadow", "Мягкая тень", StyleCat.SHADOW, look(listOf(Fill(0xFFFFFFFF)), effects = listOf(Effect(color = 0x24000000, y = 16f, blur = 40f, spread = -8f)), r = 24f)),
    st("elev2", "Elevation 2", "Уровень 2", StyleCat.SHADOW, look(listOf(Fill(0xFFFFFFFF)), effects = elev(2), r = 16f)),
    st("elev5", "Elevation 5", "Уровень 5", StyleCat.SHADOW, look(listOf(Fill(0xFFFFFFFF)), effects = elev(5), r = 16f)),
    st("layered", "Layered", "Многослойная", StyleCat.SHADOW, look(listOf(Fill(0xFFFFFFFF)), effects = listOf(
        Effect(color = 0x0F000000, y = 1f, blur = 1f), Effect(color = 0x0F000000, y = 4f, blur = 6f), Effect(color = 0x14000000, y = 12f, blur = 24f), Effect(color = 0x14000000, y = 32f, blur = 64f),
    ), r = 20f)),
    st("float", "Floating", "Парящая", StyleCat.SHADOW, look(listOf(Fill(0xFFFFFFFF)), effects = listOf(Effect(color = 0x336750A4, y = 24f, blur = 48f, spread = -12f)), r = 24f)),
    st("hard", "Hard offset", "Жёсткая смещённая", StyleCat.SHADOW, look(listOf(Fill(0xFFFFF59A)), listOf(StrokeStyle(0xFF1D1B20, 2f, align = 1)), listOf(Effect(color = 0xFF1D1B20, x = 6f, y = 6f, blur = 0f)), r = 12f)),
    st("inset", "Pressed in", "Вдавленная", StyleCat.SHADOW, look(listOf(Fill(0xFFECE6F0)), effects = listOf(Effect(EffectType.INNER_SHADOW, color = 0x33000000, y = 3f, blur = 8f)), r = 20f)),
    st("clay", "Clay", "Глина", StyleCat.SHADOW, look(listOf(Fill(0xFFF3EDF7)), effects = listOf(
        Effect(color = 0x33000000, x = 8f, y = 8f, blur = 20f), Effect(color = 0xFFFFFFFF, x = -8f, y = -8f, blur = 20f), Effect(EffectType.INNER_SHADOW, color = 0x1A000000, x = -4f, y = -4f, blur = 10f),
    ), r = 28f)),
    // Effects
    st("neon", "Neon", "Неон", StyleCat.FX, look(listOf(Fill(0xFF1D1B20)), listOf(StrokeStyle(0xFFFF4FD8, 2f, align = 1)),
        listOf(Effect(color = 0xCCFF4FD8, y = 0f, blur = 24f), Effect(EffectType.INNER_SHADOW, color = 0x66FF4FD8, y = 0f, blur = 12f)), r = 20f)),
    st("neon-cyan", "Cyan neon", "Голубой неон", StyleCat.FX, look(listOf(Fill(0xFF0B1220)), listOf(StrokeStyle(0xFF4FF2FF, 2f, align = 1)),
        listOf(Effect(color = 0xCC4FF2FF, y = 0f, blur = 24f), Effect(EffectType.INNER_SHADOW, color = 0x664FF2FF, y = 0f, blur = 12f)), r = 20f)),
    st("glow", "Soft glow", "Мягкое свечение", StyleCat.FX, look(listOf(Fill(0xFF6750A4)), effects = listOf(Effect(color = 0x996750A4, y = 0f, blur = 32f)), r = 24f)),
    st("lit", "Lit from above", "Свет сверху", StyleCat.FX, look(listOf(Fill(0xFF6750A4)), effects = listOf(Effect(EffectType.LIGHT, color = 0xFFFFF4E0, color2 = 0xFF000000, light = 60f, angle = 0f, spread = 70f)), r = 24f)),
    st("paper", "Paper", "Бумага", StyleCat.FX, look(listOf(Fill(0xFFFBF5E8)), effects = listOf(
        Effect(EffectType.NOISE, color = 0x26000000, size = 1f, density = 0.5f), Effect(color = 0x1F5D4037, y = 2f, blur = 6f),
    ), r = 6f)),
    st("grain", "Grainy gradient", "Зернистый градиент", StyleCat.FX, look(listOf(grad(0xFFFF8A65, 0xFF7E57C2, angle = 135f)), effects = listOf(Effect(EffectType.NOISE, color = 0x33FFFFFF, size = 1f, density = 0.6f)), r = 28f)),
    st("outline", "Outline", "Контур", StyleCat.FX, look(strokes = listOf(StrokeStyle(0xFF1D1B20, 2f, align = 1)), r = 16f)),
    st("dashed", "Dashed", "Пунктир", StyleCat.FX, look(strokes = listOf(StrokeStyle(0xFF6750A4, 2f, align = 1, dash = 8f, gap = 6f, cap = 1)), r = 16f)),
    // Photo looks (work on photos and PNGs)
    st("photo-bw", "Black & white", "Чёрно-белое", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.TINT, light = 100f, mode = 5)), r = 16f)),
    st("photo-sepia", "Sepia", "Сепия", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.TINT, light = 100f, mode = 6)), r = 16f)),
    st("photo-invert", "Invert", "Инверсия", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.TINT, light = 100f, mode = 4)), r = 16f)),
    st("photo-duo", "Duotone", "Дуотон", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.TINT, color = 0xFF6750A4, color2 = 0xFFFF8A65, light = 100f, angle = 135f, mode = 0)), r = 16f)),
    st("photo-warm", "Warm light", "Тёплый свет", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.LIGHT, color = 0xFFFFC37A, color2 = 0xFF1A0E00, light = 55f, angle = -45f, spread = 80f)), r = 16f)),
    st("photo-paint", "Paint white", "Окрасить в белый", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.TINT, color = 0xFFFFFFFF, light = 100f, mode = 3)), r = 16f)),
    st("photo-vignette", "Vignette", "Виньетка", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 80f, mode = 0)), r = 16f)),
    st("photo-vintage", "Vintage", "Винтаж", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 90f, mode = 9)), r = 16f)),
    st("photo-matte", "Matte", "Матовое", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 80f, mode = 5)), r = 16f)),
    st("photo-warmf", "Warm", "Тёплое", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 70f, mode = 3)), r = 16f)),
    st("photo-coolf", "Cool", "Холодное", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 70f, mode = 4)), r = 16f)),
    st("photo-night", "Night", "Ночь", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 85f, mode = 11)), r = 16f)),
    st("photo-dream", "Dream", "Мечта", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 80f, mode = 12)), r = 16f)),
    st("photo-contrast", "Punchy", "Сочное", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 80f, mode = 10)), r = 16f)),
    st("photo-duo-purple", "Purple duotone", "Фиолетовый дуотон", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, color = 0xFF2A1B6B, color2 = 0xFFFFC2A8, light = 100f, mode = 8)), r = 16f)),
    st("photo-duo-teal", "Teal duotone", "Бирюзовый дуотон", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, color = 0xFF003840, color2 = 0xFFB9FFE5, light = 100f, mode = 8)), r = 16f)),
    st("photo-retro-tv", "Retro screen", "Ретро-экран", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 80f, mode = 7), Effect(EffectType.FILTER, light = 50f, mode = 0)), r = 16f)),
    st("photo-gloss", "Glossy", "Глянцевое", StyleCat.PHOTO, look(effects = listOf(Effect(EffectType.FILTER, light = 80f, mode = 6)), r = 16f)),
    // More surfaces and effects
    st("card-dark", "Dark card", "Тёмная карточка", StyleCat.SURFACE, look(listOf(Fill(0xFF2B2930)), r = 12f, effects = elev(1))),
    st("pill-tag", "Tag", "Метка", StyleCat.SURFACE, look(listOf(Fill(0xFFFFD8E4)), r = 999f)),
    st("error", "Error container", "Контейнер ошибки", StyleCat.SURFACE, look(listOf(Fill(0xFFF9DEDC)), r = 12f)),
    st("snackbar", "Snackbar", "Снекбар", StyleCat.SURFACE, look(listOf(Fill(0xFF322F35)), r = 4f, effects = elev(3))),
    st("tooltip", "Tooltip", "Подсказка", StyleCat.SURFACE, look(listOf(Fill(0xFF322F35)), r = 4f)),
    st("bubble", "Chat bubble", "Пузырь чата", StyleCat.SURFACE, look(listOf(Fill(0xFF6750A4)), r = 20f)),
    st("rainbow", "Rainbow", "Радуга", StyleCat.GRADIENT, look(listOf(grad(0xFFFF5F6D, 0xFFFFC371, 0xFF7CF29C, 0xFF4FC3F7, 0xFFB388FF, angle = 0f)), r = 28f)),
    st("mesh-pastel", "Pastel mesh", "Пастель", StyleCat.GRADIENT, look(listOf(grad(0xFFFFE0F0, 0xFFE0F0FF, 0xFFE8FFE0, type = FillType.RADIAL)), r = 28f)),
    st("cosmic", "Cosmic", "Космос", StyleCat.GRADIENT, look(listOf(grad(0xFF0F0C29, 0xFF302B63, 0xFF24243E, angle = 160f)), effects = listOf(Effect(EffectType.NOISE, color = 0x26FFFFFF, size = 1f, density = 0.3f)), r = 28f)),
    st("lime", "Lime", "Лайм", StyleCat.GRADIENT, look(listOf(grad(0xFFF9F871, 0xFF7BE495, angle = 120f)), r = 28f)),
    st("berry", "Berry", "Ягода", StyleCat.GRADIENT, look(listOf(grad(0xFF8E2DE2, 0xFFFF0080, angle = 135f)), r = 28f)),
    st("bronze", "Bronze", "Бронза", StyleCat.GRADIENT, look(listOf(grad(0xFFE3A869, 0xFF8C5A2B, 0xFFF2C79B, 0xFF6E4420, angle = 90f)), r = 20f)),
    st("glass-tinted", "Tinted glass", "Цветное стекло", StyleCat.GLASS, look(listOf(Fill(0x406750A4)), listOf(StrokeStyle(0x66FFFFFF, 1f, align = 1)), listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 24f)), r = 24f)),
    st("glass-pill", "Glass pill", "Стеклянная таблетка", StyleCat.GLASS, look(listOf(Fill(0x33FFFFFF)), effects = listOf(Effect(EffectType.GLASS, blur = 8f), Effect(color = 0x26000000, y = 8f, blur = 24f)), r = 999f)),
    st("shadow-color", "Coloured shadow", "Цветная тень", StyleCat.SHADOW, look(listOf(Fill(0xFFFF6E7F)), effects = listOf(Effect(color = 0x80FF6E7F, y = 14f, blur = 30f, spread = -6f)), r = 20f)),
    st("shadow-long", "Long shadow", "Длинная тень", StyleCat.SHADOW, look(listOf(Fill(0xFFFFFFFF)), effects = listOf(Effect(color = 0x1F000000, x = 16f, y = 16f, blur = 0f), Effect(color = 0x14000000, x = 32f, y = 32f, blur = 0f)), r = 16f)),
    st("shadow-ring", "Focus ring", "Кольцо фокуса", StyleCat.SHADOW, look(listOf(Fill(0xFFFFFFFF)), effects = listOf(Effect(color = 0xFF6750A4, y = 0f, blur = 0f, spread = 3f)), r = 12f)),
    st("sticker", "Sticker", "Стикер", StyleCat.FX, look(listOf(Fill(0xFFFFF59A)), listOf(StrokeStyle(0xFFFFFFFF, 6f, align = 2)), listOf(Effect(color = 0x40000000, y = 4f, blur = 10f)), r = 16f)),
    st("retro", "Retro", "Ретро", StyleCat.FX, look(listOf(Fill(0xFFFFE6B3)), listOf(StrokeStyle(0xFF3E2723, 3f, align = 1)), listOf(Effect(color = 0xFFFF7043, x = 8f, y = 8f, blur = 0f)), r = 0f)),
    st("gloss-btn", "Glossy button", "Глянцевая кнопка", StyleCat.FX, look(listOf(grad(0xFF7C4DFF, 0xFF4A2BCC, angle = 90f)), effects = listOf(Effect(EffectType.FILTER, light = 70f, mode = 6), Effect(color = 0x664A2BCC, y = 6f, blur = 14f)), r = 999f)),
    st("crt", "CRT", "Кинескоп", StyleCat.FX, look(listOf(Fill(0xFF0B2B12)), effects = listOf(Effect(EffectType.FILTER, light = 90f, mode = 7), Effect(EffectType.INNER_SHADOW, color = 0x9939FF7A, y = 0f, blur = 20f)), r = 20f)),
    // Type: the M3 type scale and display looks
    st("display", "Display large", "Display large", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 57f, weight = 400, spacing = -0.25f, lh = 64f)),
    st("display-bold", "Display bold", "Крупный жирный", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 57f, weight = 800, spacing = -1f)),
    st("headline", "Headline medium", "Headline medium", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 28f, weight = 400, lh = 36f)),
    st("title", "Title large", "Title large", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 22f, weight = 400, lh = 28f)),
    st("title-medium", "Title medium", "Title medium", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 16f, weight = 500, spacing = 0.15f, lh = 24f)),
    st("body", "Body large", "Body large", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 16f, weight = 400, spacing = 0.5f, lh = 24f)),
    st("body-medium", "Body medium", "Body medium", StyleCat.TEXT, look(listOf(Fill(0xFF49454F)), text = true, size = 14f, weight = 400, spacing = 0.25f, lh = 20f)),
    st("label", "Label large", "Label large", StyleCat.TEXT, look(listOf(Fill(0xFF6750A4)), text = true, size = 14f, weight = 500, spacing = 0.1f, lh = 20f)),
    st("label-caps", "Label caps", "Подпись капсом", StyleCat.TEXT, look(listOf(Fill(0xFF6750A4)), text = true, size = 12f, weight = 700, spacing = 1.5f, case = 1)),
    st("gradient-text", "Gradient type", "Градиентный текст", StyleCat.TEXT, look(listOf(grad(0xFFFF6E7F, 0xFFB15CFF, angle = 0f)), text = true, size = 40f, weight = 800)),
    st("headline-small", "Headline small", "Headline small", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 24f, weight = 400, lh = 32f)),
    st("body-small", "Body small", "Body small", StyleCat.TEXT, look(listOf(Fill(0xFF49454F)), text = true, size = 12f, weight = 400, spacing = 0.4f, lh = 16f)),
    st("label-small", "Label small", "Label small", StyleCat.TEXT, look(listOf(Fill(0xFF49454F)), text = true, size = 11f, weight = 500, spacing = 0.5f, lh = 16f)),
    st("hero", "Hero", "Герой", StyleCat.TEXT, look(listOf(Fill(0xFF1D1B20)), text = true, size = 72f, weight = 900, spacing = -2f)),
    st("muted", "Muted note", "Приглушённая заметка", StyleCat.TEXT, look(listOf(Fill(0x991D1B20)), text = true, size = 13f, weight = 400)),
    st("sunset-text", "Sunset type", "Закатный текст", StyleCat.TEXT, look(listOf(grad(0xFFFFB86B, 0xFFFF6E7F, angle = 0f)), text = true, size = 40f, weight = 800)),
    st("outline-text", "Outlined type", "Контурный текст", StyleCat.TEXT, look(strokes = listOf(StrokeStyle(0xFF1D1B20, 1.5f)), text = true, size = 48f, weight = 900)),
    st("neon-text", "Neon type", "Неоновый текст", StyleCat.TEXT, look(listOf(Fill(0xFFFFE6FA)), text = true, size = 40f, weight = 700, effects = listOf(Effect(color = 0xFFFF4FD8, y = 0f, blur = 16f)))),
)

/** Figma-like styles: save the selection's look and put it on anything in one tap; ready-made looks below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StylesSheet(state: EditorState, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<app.maket.model.SavedStyle?>(null) }
    val hasSelection = state.selection.isNotEmpty()
    // The category shown first follows what's selected: type for a text, photo looks for an image
    val firstSel = state.selectedNodes.firstOrNull()
    var cat by remember { mutableStateOf(when (firstSel?.type) { NodeType.TEXT -> StyleCat.TEXT; NodeType.IMAGE -> StyleCat.PHOTO; else -> StyleCat.SURFACE }) }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (app.maket.ui.theme.isExpressive) {
                app.maket.ui.components.MarkShape(androidx.compose.material.icons.Icons.Outlined.Palette, app.maket.ui.components.UiShapes.Flower, app.maket.ui.components.toneOf(2), 52.dp)
                Spacer(Modifier.width(14.dp))
            }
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
            item(span = { GridItemSpan(maxLineSpan) }, key = "builtinTitle") {
                Column {
                    SheetLabel(tr("Ready-made", "Готовые"))
                    // Categories: Material surfaces, gradients, glass, shadows, effects, photo looks, type
                    Row(Modifier.fillMaxWidth().then(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StyleCat.entries.forEach { c ->
                            app.maket.ui.components.TonalChip(c == cat, { Haptics.play(Haptic.TICK); cat = c }, label = { Text(c.title(), maxLines = 1, softWrap = false) })
                        }
                    }
                }
            }
            items(BuiltInStyles.filter { it.cat == cat }, key = { it.key }) { st ->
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
        } else (if (look.fills.isEmpty() && look.strokes.isEmpty() && look.effects.any { it.type == EffectType.TINT || it.type == EffectType.LIGHT || it.type == EffectType.FILTER })
            // Photo looks: shown on a colourful sample so the change can be seen
            look.copy(fills = listOf(Fill(0xFFFF8A65, type = FillType.LINEAR, angle = 45f, stops = listOf(GradientStop(0f, 0xFFFFC857), GradientStop(0.5f, 0xFFFF6E7F), GradientStop(1f, 0xFF3D7BFF)))))
        else look).copy(id = "s", x = 18f, y = 18f, w = 56f, h = 56f, cornerRadius = look.cornerRadius.coerceAtMost(28f).let { if (look.cornerRadius >= 999f) 28f else it * 0.8f })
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
            title, style = MaterialTheme.typography.labelMedium, minLines = 2, maxLines = 2,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
        )
    }
}
