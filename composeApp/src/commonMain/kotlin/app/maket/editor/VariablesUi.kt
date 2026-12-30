// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import app.maket.ui.components.sheetWindow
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

/** The variables used most on this page first; [q]: only those whose names have all its words. */
private fun EditorState.varsFor(q: String): List<app.maket.model.ColorVar> {
    val all = document.colorVars
    val words = q.lowercase().split(' ', '/').filter { it.isNotEmpty() }
    if (words.isNotEmpty()) return all.filter { v -> v.name.lowercase().let { n -> words.all { it in n } } }
    if (all.size <= FEW_VARS) return all
    val used = HashMap<String, Int>()
    for (n in nodes) { n.fills.forEach { f -> f.varId?.let { used[it] = (used[it] ?: 0) + 1 } }; n.strokes.forEach { s -> s.varId?.let { used[it] = (used[it] ?: 0) + 1 } } }
    return all.sortedByDescending { used[it.id] ?: 0 }
}

/** More of them than this don't stand in a row: they are looked for by name. */
private const val FEW_VARS = 14

/** Colour variables to pick from. A design from Figma may have hundreds: then the used ones, and a search. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun VarPicks(state: EditorState, onPick: (app.maket.model.ColorVar) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val many = state.document.colorVars.size > FEW_VARS
    var query by remember { mutableStateOf("") }
    val list = remember(state.document.colorVars, state.nodes, query) { state.varsFor(query) }
    val first = state.document.varModes.firstOrNull()?.id
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (many) Row(
            Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainerHighest).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(tr("Find among ${state.document.colorVars.size}", "Найти среди ${state.document.colorVars.size}"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary), modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotEmpty()) IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.Close, tr("Clear", "Очистить"), Modifier.size(18.dp)) }
        }
        val shown = list.take(if (!many) FEW_VARS else if (query.isEmpty()) 8 else 30)
        fun colorOf(v: app.maket.model.ColorVar) = Color(v.values[first] ?: v.values.values.firstOrNull() ?: 0xFF000000)
        // Names from Figma are paths, long ones: each on its own row, what it is above where it is, nothing cut off
        if (many) Column {
            shown.forEach { v ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Haptics.play(Haptic.TICK); onPick(v) }.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ColorSwatch(colorOf(v), size = 28.dp)
                    Column(Modifier.weight(1f)) {
                        Text(v.name.substringAfterLast('/').trim().ifEmpty { v.name }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                        if ('/' in v.name) Text(v.name.substringBeforeLast('/').split('/').joinToString(" / ") { it.trim() }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            if (list.size > shown.size) Text(
                tr("${list.size - shown.size} more — look by name", "Ещё ${list.size - shown.size} — ищите по названию"),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            )
        } else androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { v ->
                TonalChip(selected = false, onClick = { Haptics.play(Haptic.TICK); onPick(v) }, label = { Text(v.name, maxLines = 1, softWrap = false) }, leadingIcon = { ColorSwatch(colorOf(v), size = 18.dp) })
            }
        }
        if (list.isEmpty()) Text(tr("Nothing by that name", "С таким названием ничего нет"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** Under a fill / stroke: the colour variable it uses (tap ✕ to detach), or the variables to pick, or make one. */
@Composable
internal fun VarBindRow(state: EditorState, varId: String?, color: Long, onBind: (String?) -> Unit) {
    val vars = state.document.colorVars
    val bound = vars.firstOrNull { it.id == varId }
    var all by remember { mutableStateOf(false) }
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
            if (vars.size > FEW_VARS) TonalChip(selected = all, onClick = { all = !all }, label = { Text(tr("From ${vars.size} variables", "Из ${vars.size} переменных")) }, leadingIcon = { Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp)) })
            else vars.forEach { v ->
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
    if (all && bound == null) Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { VarPicks(state) { all = false; onBind(it.id) } }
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
        val colors = MaterialTheme.colorScheme // (those of the sheet)
        app.maket.ui.components.SheetTitle(tr("Variables", "Переменные"))
        val modes = state.document.varModes
        val vars = state.document.colorVars
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f, fill = false).sheetWindow(scroll).verticalScroll(scroll).padding(bottom = 16.dp)) {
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
            // (hundreds of them, in designs from Figma: by name, and a screenful at a time)
            var query by remember { mutableStateOf("") }
            var shown by remember { mutableStateOf(24) }
            if (vars.size > 24) OutlinedTextField(
                query, { query = it; shown = 24 }, singleLine = true, shape = if (app.maket.ui.theme.isExpressive) MaterialTheme.shapes.large else MaterialTheme.shapes.extraSmall,
                placeholder = { Text(tr("Find among ${vars.size}", "Найти среди ${vars.size}")) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            val found = if (query.isBlank()) vars else vars.filter { v -> query.lowercase().split(' ', '/').all { it in v.name.lowercase() } }
            found.take(shown).forEach { v ->
                var name by remember(v.id) { mutableStateOf(v.name) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(app.maket.ui.theme.rounded(20.dp)).background(app.maket.ui.components.sheetCard()).padding(12.dp)) {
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
            if (found.size > shown) TextButton(onClick = { shown += 60 }, modifier = Modifier.padding(horizontal = 8.dp)) { Text(tr("Show more (${found.size - shown})", "Показать ещё (${found.size - shown})")) }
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
    app.maket.ui.components.FloatingSheet(onDismissRequest = close, halfFraction = 0.74f) {
        val colors = MaterialTheme.colorScheme // (those of the sheet)
        app.maket.ui.components.SheetTitle(tr("Replace icon", "Заменить иконку"))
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
            listOf("Material", "iOS", tr("Basic", "Базовые"), tr("Mine", "Мои")), if (pack == MyIcons.PACK) 3 else pack, { pack = if (it == 3) MyIcons.PACK else it; app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK) },
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), height = 40.dp,
        )
        Box(Modifier.weight(1f)) { IconsTab(state, query, compact = true, pack = pack, onClose = close) }
    }
}
