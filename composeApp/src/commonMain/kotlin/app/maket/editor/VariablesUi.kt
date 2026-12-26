// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import app.maket.ui.components.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.Node
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.ColorSwatch
import app.maket.ui.components.GroupLabel
import app.maket.ui.components.TonalChip
import app.maket.ui.components.takesFocus
import app.maket.ui.tr

/** Under a fill / stroke: the colour variable it uses (tap ✕ to detach), or the variables to pick, or make one. */
@Composable
internal fun VarBindRow(state: EditorState, varId: String?, color: Long, onBind: (String?) -> Unit) {
    val vars = state.document.colorVars
    val bound = vars.firstOrNull { it.id == varId }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (bound != null) {
            TonalChip(
                selected = true, onClick = { state.varsSheet = true },
                label = { Text(bound.name) },
                leadingIcon = { ColorSwatch(Color(color), size = 18.dp) },
            )
            TonalChip(selected = false, onClick = { onBind(null) }, label = { Text(tr("Detach", "Отвязать")) }, leadingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(18.dp)) })
        } else {
            vars.forEach { v ->
                val c = v.values[state.document.varModes.firstOrNull()?.id] ?: 0xFF000000
                TonalChip(selected = false, onClick = { onBind(v.id) }, label = { Text(v.name) }, leadingIcon = { ColorSwatch(Color(c), size = 18.dp) })
            }
            TonalChip(
                selected = false,
                onClick = { val id = state.addColorVar(color); onBind(id) },
                label = { Text(tr("Make variable", "В переменную")) },
                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) },
            )
        }
        if (vars.isNotEmpty()) TonalChip(selected = false, onClick = { state.varsSheet = true }, label = { Text(tr("Variables", "Переменные")) }, leadingIcon = { Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp)) })
    }
}

/** A frame's variable mode (Figma: everything inside switches, e.g. Light → Dark). */
@Composable
internal fun FrameModeRow(state: EditorState, n: Node) {
    GroupLabel(tr("Variable mode", "Режим переменных"))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TonalChip(selected = n.varMode == null, onClick = { state.setFrameMode(n.id, null) }, label = { Text(tr("Auto", "Авто")) })
        state.document.varModes.forEach { m ->
            TonalChip(
                selected = n.varMode == m.id, onClick = { state.setFrameMode(n.id, m.id) }, label = { Text(m.name) },
                leadingIcon = if (n.varMode == m.id) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

/** Every colour variable with a value per mode: rename, recolour, add / remove variables and modes. */
@Composable
internal fun VariablesSheet(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<Pair<String, String>?>(null) }
    app.maket.ui.components.FloatingSheet(onDismissRequest = { state.varsSheet = false }) {
        Text(tr("Variables", "Переменные"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
        val modes = state.document.varModes
        val vars = state.document.colorVars
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            GroupLabel(tr("Modes", "Режимы"))
            modes.forEach { m ->
                var name by remember(m.id) { mutableStateOf(m.name) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(name, { name = it; state.renameVarMode(m.id, it) }, singleLine = true, shape = if (app.maket.ui.theme.isExpressive) MaterialTheme.shapes.large else MaterialTheme.shapes.extraSmall, modifier = Modifier.weight(1f))
                    if (modes.size > 1) IconButton(onClick = { state.deleteVarMode(m.id) }) { Icon(Icons.Outlined.Delete, tr("Remove mode", "Удалить режим")) }
                }
            }
            TextButton(onClick = { state.addVarMode() }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Add mode", "Добавить режим"))
            }
            GroupLabel(tr("Colors", "Цвета"))
            if (vars.isEmpty()) Text(
                tr("Make a variable from any fill (“Make variable” under the colour).", "Создайте переменную из любой заливки («В переменную» под цветом)."),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp),
            )
            vars.forEach { v ->
                var name by remember(v.id) { mutableStateOf(v.name) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(app.maket.ui.theme.rounded(20.dp)).background(colors.surfaceContainerHigh).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            name, { name = it; state.renameVar(v.id, it) }, singleLine = true,
                            textStyle = MaterialTheme.typography.titleSmall.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { state.deleteVar(v.id) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Delete, tr("Remove", "Удалить"), Modifier.size(20.dp)) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        modes.forEach { m ->
                            val c = v.values[m.id] ?: 0xFF000000
                            val sel = editing == (v.id to m.id)
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { Haptics.play(Haptic.CLICK); editing = if (sel) null else v.id to m.id }) {
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).border(2.dp, if (sel) colors.primary else Color.Transparent, RoundedCornerShape(12.dp))) {
                                    ColorSwatch(Color(c), size = 40.dp)
                                }
                                Text(m.name, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    val e = editing
                    if (e != null && e.first == v.id) {
                        Spacer(Modifier.height(8.dp))
                        InlineColorPicker(v.values[e.second] ?: 0xFF000000, { c, _ -> state.setVarValue(v.id, e.second, c) }, "var-${v.id}-${e.second}")
                    }
                }
            }
        }
    }
}

/**
 * Replace icon: the icon libraries in a sheet — which pack, which style — and the picked one takes the layer's place, size and
 * colour. On top, the same icon in its other styles.
 */
@Composable
internal fun IconSwapSheet(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val close = { state.iconSheetFor = null; state.iconSwapTarget = null }
    val name = state.iconSheetFor?.let { state.nodeMap[it]?.name }.orEmpty()
    val from = remember(name) { if (name.isIconLayer()) iconPackOf(name, state.iconKit ?: state.libraryKit) else null }
    var pack by remember { mutableStateOf(from ?: state.iconKit ?: state.libraryKit) }
    app.maket.ui.components.FloatingSheet(onDismissRequest = close, containerColor = colors.surfaceContainerLow, halfFraction = 0.74f) {
        Text(tr("Replace icon", "Заменить иконку"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp, bottom = 12.dp))
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerHighest).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(tr("Search icons", "Поиск иконок"), color = colors.onSurfaceVariant)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary), modifier = Modifier.fillMaxWidth().takesFocus(computerOnly = true))
            }
        }
        if (from != null && query.isEmpty()) SameIconRow(state, name, from)
        app.maket.ui.components.ConnectedToggle(
            listOf("Material", "iOS", tr("Basic", "Базовые")), pack, { pack = it; app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK) },
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), height = 40.dp,
        )
        Box(Modifier.weight(1f)) { IconsTab(state, query, compact = true, pack = pack, onClose = close) }
    }
}
