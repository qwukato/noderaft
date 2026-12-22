// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr

/**
 * The set's switcher over the canvas: a quiet row of the variation names, shown only while the page has
 * variations. A tap shows that variation in place (same view, same selection).
 */
@Composable
internal fun VariationSwitcher(state: EditorState, modifier: Modifier = Modifier) {
    val set = state.variations
    val colors = MaterialTheme.colorScheme
    AnimatedVisibility(
        set.size > 1 && !state.prototypeMode,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
        modifier = modifier,
    ) {
        Surface(shape = CircleShape, color = app.maket.ui.theme.chromeColor().copy(alpha = 0.94f), shadowElevation = 2.dp) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The set's mark: opens the variations sheet
                Box(
                    Modifier.size(32.dp).clip(CircleShape).clickable { Haptics.play(Haptic.CLICK); state.variationsOpen = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Contrast, tr("Variations", "Вариации"), Modifier.size(16.dp), tint = colors.onSurfaceVariant) }
                set.forEach { p ->
                    val on = p.id == state.pageId
                    val bg by animateColorAsState(if (on) colors.secondaryContainer else Color.Transparent, label = "var-bg")
                    val fg by animateColorAsState(if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, label = "var-fg")
                    Box(
                        Modifier.height(32.dp).widthIn(min = 48.dp).clip(CircleShape).background(bg)
                            .clickable { state.switchVariation(p.id) }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(p.themeName(), style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
                    }
                }
            }
        }
    }
}

/**
 * In the properties of a layer on a variation: says when its look is its own here, with a way back to the main
 * page's look. Nothing is shown otherwise.
 */
@Composable
internal fun VariationLookRow(state: EditorState, modifier: Modifier = Modifier) {
    val own = state.ownLookLayers()
    val colors = MaterialTheme.colorScheme
    AnimatedVisibility(own.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically(), modifier = modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainerHighest)
                .padding(start = 14.dp, end = 4.dp).heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Palette, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Text(
                tr("Own look in “${state.page.themeName()}”", "Свой вид в «${state.page.themeName()}»"),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { state.resetLookToMain() }) { Text(tr("Reset", "Сбросить")) }
        }
    }
}

/**
 * Variations: pages with one layout and their own look. Lists the set (tap to switch, rename, unlink) and makes a new
 * variation — as it is, dark or light, or in one of the file's variable modes.
 */
@Composable
internal fun VariationsSheet(state: EditorState) {
    val close = { state.variationsOpen = false }
    val colors = MaterialTheme.colorScheme
    val set = state.variations
    var start by remember { mutableStateOf(if (state.pageIsDark()) VariationStart.LIGHT else VariationStart.DARK) }
    var mode by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf(state.suggestedVariationName(start)) }
    var nameTouched by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    fun pick(s: VariationStart) {
        Haptics.play(Haptic.TICK)
        start = s
        if (!nameTouched) name = state.suggestedVariationName(s)
    }
    app.maket.ui.components.AnimatedDialog(onDismissRequest = close) {
        app.maket.ui.components.DialogCard(
            tr("Variations", "Вариации"), icon = Icons.Outlined.Contrast,
            buttons = {
                TextButton(onClick = close) { Text(tr("Close", "Закрыть")) }
                val create = {
                    state.createVariation(name, start, mode)
                    close()
                }
                if (app.maket.ui.theme.isExpressive) androidx.compose.material3.Button(onClick = create) { Text(tr("Create", "Создать")) }
                else TextButton(onClick = create) { Text(tr("Create", "Создать")) }
            },
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tr(
                        "One layout, several looks. Move, resize or add a layer on any variation and it changes on all of them; colours, corners and effects stay each variation's own.",
                        "Одна компоновка — несколько видов. Двигайте, меняйте размер или добавляйте слои на любой вариации — это повторится на всех; цвета, скругления и эффекты у каждой свои.",
                    ),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
                if (set.size > 1) {
                    // The set: tap a row to show it
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        set.forEachIndexed { i, p ->
                            val on = p.id == state.pageId
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(if (i == 0) 20.dp else 4.dp, if (i == 0) 20.dp else 4.dp, if (i == set.lastIndex) 20.dp else 4.dp, if (i == set.lastIndex) 20.dp else 4.dp))
                                    .background(if (on) colors.secondaryContainer else colors.surfaceContainerHighest)
                                    .clickable { state.switchVariation(p.id) }
                                    .padding(start = 16.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val fg = if (on) colors.onSecondaryContainer else colors.onSurface
                                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                    if (on) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = fg)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.themeName(), style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (p.variantOf == null) tr("Main page", "Основная страница") else tr("Variation", "Вариация"),
                                        style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.72f),
                                    )
                                }
                                app.maket.ui.components.Tip(tr("Rename", "Переименовать")) {
                                    IconButton(onClick = { renaming = p.id }) { Icon(Icons.Outlined.Edit, tr("Rename", "Переименовать"), Modifier.size(18.dp), tint = fg.copy(alpha = 0.8f)) }
                                }
                                if (p.variantOf != null) app.maket.ui.components.Tip(tr("Unlink", "Отвязать")) {
                                    IconButton(onClick = { state.unlinkVariation(p.id) }) { Icon(Icons.Outlined.LinkOff, tr("Unlink", "Отвязать"), Modifier.size(18.dp), tint = fg.copy(alpha = 0.8f)) }
                                }
                            }
                        }
                    }
                }
                Text(tr("New variation", "Новая вариация"), style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(top = 4.dp))
                // How it starts: as it is, or in the other theme (greys swap, colours take a tone that reads there)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    app.maket.ui.components.TonalChip(start == VariationStart.DARK, { pick(VariationStart.DARK) }, label = { Text(tr("Dark", "Тёмная")) }, leadingIcon = { Icon(Icons.Outlined.DarkMode, null, Modifier.size(18.dp)) })
                    app.maket.ui.components.TonalChip(start == VariationStart.LIGHT, { pick(VariationStart.LIGHT) }, label = { Text(tr("Light", "Светлая")) }, leadingIcon = { Icon(Icons.Outlined.LightMode, null, Modifier.size(18.dp)) })
                    app.maket.ui.components.TonalChip(start == VariationStart.SAME, { pick(VariationStart.SAME) }, label = { Text(tr("Same colours", "Те же цвета")) }, leadingIcon = { Icon(Icons.Outlined.Palette, null, Modifier.size(18.dp)) })
                }
                // The file's variable modes: the variation's screens take the chosen one
                val modes = state.document.varModes
                if (modes.size > 1) {
                    Text(tr("Variable mode", "Режим переменных"), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        app.maket.ui.components.TonalChip(mode == null, { Haptics.play(Haptic.TICK); mode = null }, label = { Text(tr("As now", "Как сейчас")) })
                        modes.forEach { m ->
                            app.maket.ui.components.TonalChip(mode == m.id, {
                                Haptics.play(Haptic.TICK)
                                mode = m.id
                                if (!nameTouched) name = m.name
                            }, label = { Text(m.name) })
                        }
                    }
                }
                androidx.compose.material3.TextField(
                    value = name,
                    onValueChange = { name = it; nameTouched = true },
                    singleLine = true,
                    label = { Text(tr("Name", "Название")) },
                    shape = if (app.maket.ui.theme.isExpressive) RoundedCornerShape(16.dp) else androidx.compose.material3.TextFieldDefaults.shape,
                    colors = if (app.maket.ui.theme.isExpressive) androidx.compose.material3.TextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceContainerHighest,
                        unfocusedContainerColor = colors.surfaceContainerHighest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ) else androidx.compose.material3.TextFieldDefaults.colors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    renaming?.let { id ->
        val p = state.document.pages.firstOrNull { it.id == id }
        if (p != null) app.maket.ui.components.RenameDialog(
            tr("Rename variation", "Переименовать вариацию"), p.themeName(),
            onConfirm = { state.renameVariation(id, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
}
