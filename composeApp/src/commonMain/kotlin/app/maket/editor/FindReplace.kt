// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.maket.model.Document
import app.maket.model.FillType
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.normalized
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.LazyColumn
import app.maket.ui.components.takesFocus
import app.maket.ui.tr

/** A text layer that has what is looked for. */
internal class Found(val pageId: String, val page: String, val node: Node, val times: Int)

/** Where [q] begins in [text], one after another. */
internal fun placesOf(text: String, q: String, exact: Boolean): List<Int> {
    if (q.isEmpty()) return emptyList()
    val out = ArrayList<Int>()
    var i = text.indexOf(q, 0, !exact)
    while (i >= 0) { out += i; i = text.indexOf(q, i + q.length, !exact) }
    return out
}

internal fun Document.findText(q: String, exact: Boolean): List<Found> = if (q.isEmpty()) emptyList() else pages.flatMap { p ->
    p.nodes.mapNotNull { n -> if (n.type != NodeType.TEXT) null else placesOf(n.text, q, exact).size.takeIf { it > 0 }?.let { Found(p.id, p.name, n, it) } }
}

/** [only]: just this layer. */
internal fun Document.replaceText(q: String, with: String, exact: Boolean, only: String? = null): Document = copy(pages = pages.map { p ->
    p.copy(nodes = p.nodes.map { n ->
        if (n.type != NodeType.TEXT || only != null && n.id != only) return@map n
        val at = placesOf(n.text, q, exact)
        if (at.isEmpty()) n else n.copy(text = buildString {
            var from = 0
            for (i in at) { append(n.text, from, i); append(with); from = i + q.length }
            append(n.text, from, n.text.length)
        })
    })
})

private fun Node.colorsOf(): List<Long> = fills.filter { it.visible && it.imageId == null }.flatMap { f -> if (f.type == FillType.SOLID) listOf(f.color) else f.stops.map { it.color } } +
    strokes.filter { it.visible }.map { it.color } + effects.filter { it.visible }.map { it.color }

/** Every colour of the file and how many times it is used, the commonest first. */
internal fun Document.colorsUsed(): List<Pair<Long, Int>> =
    pages.flatMap { p -> p.nodes.flatMap { it.colorsOf() } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }

/** [from] becomes [to] wherever it is; the same colour more or less see-through follows too and keeps its own opacity. */
internal fun Document.replaceColor(from: Long, to: Long, anyAlpha: Boolean): Document {
    fun swap(c: Long): Long = when {
        c == from -> to
        anyAlpha && (c and 0xFFFFFF) == (from and 0xFFFFFF) -> (c and 0xFF000000L) or (to and 0xFFFFFF)
        else -> c
    }
    return copy(pages = pages.map { p ->
        p.copy(nodes = p.nodes.map { n ->
            val f = n.fills.map { f -> val c = swap(f.color); val s = f.stops.map { g -> val gc = swap(g.color); if (gc == g.color) g else g.copy(color = gc) }; if (c == f.color && s == f.stops) f else f.copy(color = c, stops = s, varId = if (c == f.color) f.varId else null) }
            val s = n.strokes.map { s -> val c = swap(s.color); if (c == s.color) s else s.copy(color = c) }
            val e = n.effects.map { x -> val c = swap(x.color); if (c == x.color) x else x.copy(color = c) }
            if (f == n.fills && s == n.strokes && e == n.effects) n else n.copy(fills = f, strokes = s, effects = e)
        })
    })
}

/** Find and replace through the whole file: words in the texts, or a colour. */
@Composable
internal fun FindSheet(state: EditorState, compact: Boolean, onDismiss: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        Text(tr("Find and replace", "Найти и заменить"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp))
        Text(tr("On every page of the file", "На всех страницах файла"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(12.dp))
        app.maket.ui.components.SheetTabs(listOf(tr("Text", "Текст"), tr("Colour", "Цвет")), tab, { tab = it; Haptics.play(Haptic.TICK) })
        Spacer(Modifier.height(12.dp))
        AnimatedContent(tab, Modifier.weight(1f, fill = false), transitionSpec = { fadeIn(Motion.effects()) togetherWith fadeOut(Motion.fastEffects()) }, label = "find") { t ->
            if (t == 0) TextSide(state) else ColorSide(state, compact)
        }
    }
}

private val rowGap = 2.dp
private fun rowShape(first: Boolean, last: Boolean) = RoundedCornerShape(if (first) 20.dp else 6.dp, if (first) 20.dp else 6.dp, if (last) 20.dp else 6.dp, if (last) 20.dp else 6.dp)

@Composable
private fun TextSide(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    var q by remember { mutableStateOf("") }
    var with by remember { mutableStateOf("") }
    var exact by remember { mutableStateOf(false) }
    val doc = state.document
    val found = remember(doc.pages, q, exact) { doc.findText(q, exact) }
    val times = found.sumOf { it.times }
    fun replace(only: String?) {
        state.commitDocument(state.refitted(doc.replaceText(q, with, exact, only)))
        Haptics.play(Haptic.CONFIRM)
        if (only == null) state.toast(tr("Replaced: $times", "Заменено: $times"))
    }
    Column(Modifier.imePadding()) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().takesFocus(computerOnly = true), label = { Text(tr("Find", "Найти")) }, singleLine = true, shape = app.maket.ui.theme.rounded(16.dp, 4.dp))
            OutlinedTextField(with, { with = it }, Modifier.fillMaxWidth(), label = { Text(tr("Replace with", "Заменить на")) }, singleLine = true, shape = app.maket.ui.theme.rounded(16.dp, 4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                app.maket.ui.components.TonalChip(exact, { exact = !exact; Haptics.play(Haptic.TICK) }, { Text(tr("Match case", "С учётом регистра")) })
                Spacer(Modifier.weight(1f))
                Button(onClick = { replace(null) }, enabled = times > 0) { Text(tr("Replace all", "Заменить всё")) }
            }
            Text(
                when { q.isEmpty() -> tr("Type what to look for", "Введите, что искать"); times == 0 -> tr("Nothing found", "Ничего не найдено"); else -> tr("Found: $times", "Найдено: $times") },
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f, fill = false), state = rememberLazyListState(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(rowGap)) {
            items(found.size, key = { found[it].pageId + found[it].node.id }) { i ->
                val f = found[i]
                Row(
                    Modifier.fillMaxWidth().clip(rowShape(i == 0, i == found.lastIndex)).background(colors.surfaceBright)
                        .clickable { Haptics.play(Haptic.TICK); state.showLayer(f.pageId, f.node.id) }.heightIn(min = 60.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(marked(f.node.text, q, exact), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (doc.pages.size > 1) Text(f.page, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    androidx.compose.material3.TextButton(onClick = { replace(f.node.id) }) { Text(tr("Replace", "Заменить")) }
                }
            }
        }
    }
}

/** The text round the first match, with every match in it marked. */
@Composable
private fun marked(text: String, q: String, exact: Boolean): AnnotatedString {
    val c = MaterialTheme.colorScheme
    val line = text.replace('\n', ' ')
    val first = placesOf(line, q, exact).firstOrNull() ?: 0
    val from = if (first > 28) line.lastIndexOf(' ', first - 14).coerceAtLeast(first - 24) + 1 else 0
    val s = (if (from > 0) "…" else "") + line.substring(from)
    return buildAnnotatedString {
        var at = 0
        for (i in placesOf(s, q, exact)) {
            append(s.substring(at, i))
            withStyle(SpanStyle(background = c.primaryContainer, color = c.onPrimaryContainer, fontWeight = FontWeight.SemiBold)) { append(s.substring(i, i + q.length)) }
            at = i + q.length
        }
        append(s.substring(at))
    }
}

@Composable
private fun ColorSide(state: EditorState, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val used = remember(state.document.pages) { state.document.colorsUsed() }
    // The colour being changed: [first] as it was when the picker opened, and what it has been turned into so far
    var changing by remember { mutableStateOf<Pair<Long, Document>?>(null) }
    var now by remember { mutableStateOf(0L) }
    Column {
        Text(tr("Pick a colour to change it everywhere", "Выберите цвет, чтобы изменить его везде"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
        LazyColumn(Modifier.weight(1f, fill = false), state = rememberLazyListState(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(rowGap)) {
            items(used.size, key = { used[it].first }) { i ->
                val (c, n) = used[i]
                Row(
                    Modifier.fillMaxWidth().clip(rowShape(i == 0, i == used.lastIndex)).background(colors.surfaceBright)
                        .clickable { Haptics.play(Haptic.CLICK); now = c; changing = c to state.document }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.toColor()).border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        val a = ((c ushr 24) and 0xFF).toInt()
                        Text("#" + c.toColor().toHex() + if (a < 255) "  ${a * 100 / 255}%" else "", style = MaterialTheme.typography.bodyLarge)
                        Text(tr("Used $n times", "Встречается: $n"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                }
            }
        }
    }
    changing?.let { (from, doc) ->
        ColorPickerHost(
            tr("Replace everywhere", "Заменить везде"), now.toColor(), compact, used.map { it.first }.take(24),
            onChange = { c -> now = c.toArgbLong(); state.commitDocument(doc.replaceColor(from, now, anyAlpha = true), "replace-color-$from") },
            onDismiss = { changing = null },
        )
    }
}
