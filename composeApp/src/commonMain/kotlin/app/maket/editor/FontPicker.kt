// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.layout.statusBarsPadding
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
import app.maket.ui.components.sheetWindow
import app.maket.ui.components.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.maket.ui.theme.listSegment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.FontKind
import app.maket.platform.pickAnyFile
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.ConnectedToggle
import app.maket.ui.components.takesFocus
import app.maket.ui.tr
import kotlinx.coroutines.launch

fun FontKind.title(): String = when (this) {
    FontKind.SANS -> "Google Sans"
    FontKind.ROBOTO -> "Roboto"
    FontKind.SERIF -> tr("Serif", "С засечками")
    FontKind.MONO -> tr("Monospace", "Моноширинный")
    FontKind.CURSIVE -> tr("Handwriting", "Рукописный")
}

/** Name of the font a text layer uses, as shown in the picker button. */
fun app.maket.model.Node.fontTitle(): String = fontFamily?.takeIf { FontRegistry.family(it) != null || IosFonts.face(it) != null } ?: font.title()

/**
 * Font browser: built-in fonts, fonts you added, Google Fonts (downloaded on demand) and
 * your own .ttf / .otf files or .zip archives with fonts.
 */
@Composable
fun FontPickerSheet(state: EditorState, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val n = state.selectedNodes.singleOrNull()
    // Opens where the layer's font is (Figma): its tab, scrolled to it, previews in its weight and style
    var tab by remember { mutableStateOf(if (n?.fontFamily != null && IosFonts.faces.any { it.name == n.fontFamily }) 1 else 0) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val weight = androidx.compose.ui.text.font.FontWeight((n?.fontWeight ?: 400).coerceIn(1, 1000))
    val italic = if (n?.italic == true) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { FontRegistry.ensure() }
    removing?.let { name ->
        app.maket.ui.components.ConfirmDialog(
            tr("Remove “$name”?", "Убрать «$name»?"), tr("Texts set in it will be shown in the built-in font until you add it again.", "Тексты с этим шрифтом будут показаны встроенным, пока вы не добавите его снова."),
            tr("Remove", "Убрать"), onConfirm = { FontRegistry.remove(name); state.refitTexts() }, onDismiss = { removing = null },
        )
    }
    fun applyKind(k: FontKind) {
        Haptics.play(Haptic.TICK)
        state.updateSelected { it.copy(font = k, fontFamily = null).let { n -> n.copy(fontWeight = n.availableWeights().nearest(n.fontWeight)) } }
        state.refitTexts()
    }
    fun applyFamily(name: String) {
        Haptics.play(Haptic.TICK)
        state.updateSelected { it.copy(fontFamily = name).let { n -> n.copy(fontWeight = n.availableWeights().nearest(n.fontWeight)) } }
        state.refitTexts()
    }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        val colors = MaterialTheme.colorScheme // (those of the sheet)
        androidx.compose.runtime.CompositionLocalProvider(LocalFontWeight provides weight, LocalFontStyle provides italic) {
        app.maket.ui.components.SheetTitle(tr("Fonts", "Шрифты"))
        Column(Modifier.padding(horizontal = 16.dp)) {
            ConnectedToggle(listOf(tr("On device", "На устройстве"), "iOS", "Google Fonts"), tab, { tab = it })
            Spacer(Modifier.height(12.dp))
            // Search
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(colors.surfaceContainerHighest).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(if (tab == 2) tr("Any Google Fonts family", "Любое семейство Google Fonts") else tr("Search fonts", "Поиск шрифтов"), color = colors.onSurfaceVariant)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary), modifier = Modifier.fillMaxWidth().takesFocus(computerOnly = true))
                }
            }
            Spacer(Modifier.height(12.dp))
            val q = query.trim().lowercase()
            LaunchedEffect(Unit) {
                if (n == null) return@LaunchedEffect
                val index = when (tab) {
                    0 -> onDevice("").indexOfFirst { it.shows(n.fontFamily, n.font) }.let { if (it >= 0) it + 1 else -1 }
                    1 -> IosFonts.faces.indexOfFirst { it.name == n.fontFamily }.let { if (it >= 0) it + 1 else -1 }
                    else -> -1
                }
                // A couple of rows above it stay in view, so it reads as "here, among the others"
                if (index > 0) listState.scrollToItem((index - 2).coerceAtLeast(0))
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f).sheetWindow(listState, side = 0.dp), state = listState, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (tab == 0) {
                    item {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val file = pickAnyFile(listOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-otf", "application/zip", "application/octet-stream")) ?: return@launch
                                    val added = FontRegistry.import(file.first, file.second)
                                    if (added.isEmpty()) state.toast(tr("No .ttf or .otf fonts found in this file", "В файле не нашлось шрифтов .ttf или .otf"))
                                    else {
                                        state.toast(tr("Added: ${added.joinToString()}", "Добавлено: ${added.joinToString()}"))
                                        if (n != null) applyFamily(added.first())
                                        query = ""
                                        listState.animateScrollToItem(0)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        ) {
                            Icon(Icons.Outlined.FileUpload, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Add .ttf, .otf or .zip", "Добавить .ttf, .otf или .zip"))
                        }
                    }
                    val all = onDevice(q)
                    items(all.size, key = { all[it].key }) { i ->
                        val r = all[i]
                        if (r.header != null) {
                            Text(r.header, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = if (i == 0) 4.dp else 16.dp, bottom = 6.dp))
                            return@items
                        }
                        val kind = r.kind
                        val name = r.name
                        val fam: FontFamily = kind?.family() ?: FontRegistry.family(name) ?: FontFamily.Default
                        val own = kind == null && FontRegistry.source(name) == FontSource.FILE
                        val selected = r.shows(n?.fontFamily, n?.font)
                        FontRow(
                            name, fam, selected, all.getOrNull(i - 1)?.header != null, all.getOrNull(i + 1).let { it == null || it.header != null },
                            subtitle = if (kind != null) tr("Built in", "Встроенный") else {
                                val w = FontRegistry.weights(name).orEmpty()
                                (if (own) tr("Your file", "Ваш файл") else "Google Fonts") + " · " + if (w.size <= 1) tr("one style", "одно начертание") else tr("${w.size} weights", "толщин: ${w.size}")
                            },
                            trailing = if (!own) null else ({
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selected) Icon(Icons.Outlined.Check, null, tint = colors.onSecondaryContainer)
                                    app.maket.ui.components.Tip(tr("Remove from the app", "Убрать из приложения")) {
                                        androidx.compose.material3.IconButton(onClick = { Haptics.play(Haptic.CLICK); removing = name }) { Icon(Icons.Outlined.Delete, tr("Remove", "Убрать"), tint = colors.onSurfaceVariant) }
                                    }
                                }
                            }),
                        ) {
                            if (kind != null) applyKind(kind) else applyFamily(name)
                        }
                    }
                } else if (tab == 1) {
                    item { IosFontsHeader(state, scope, onApply = { if (n != null) applyFamily(it) }) }
                    val faces = IosFonts.faces.filter { q.isEmpty() || q in it.name.lowercase() || q in it.standIn.lowercase() }
                    items(faces.size, key = { faces[it].name }) { i ->
                        val f = faces[i]
                        @Suppress("UNUSED_VARIABLE") val v = FontRegistry.version.value
                        val apple = IosFonts.usesOwn(f)
                        val standIn = IosFonts.hasStandIn(f)
                        FontRow(
                            f.name, FontRegistry.family(f.name) ?: FontFamily.Default, n?.fontFamily == f.name, i == 0, i == faces.lastIndex,
                            subtitle = when {
                                busy == f.name -> tr("Downloading ${f.standIn}…", "Загрузка ${f.standIn}…")
                                apple -> f.about() + " · " + tr("drawn with your files", "показан вашими файлами")
                                standIn -> f.about() + " · " + tr("drawn with ${f.standIn}", "показан шрифтом ${f.standIn}")
                                else -> f.about()
                            },
                            loading = busy == f.name,
                        ) {
                            if (apple || standIn) applyFamily(f.name)
                            else if (busy == null) {
                                busy = f.name
                                scope.launch {
                                    val ok = IosFonts.ensure(f)
                                    busy = null
                                    if (ok) applyFamily(f.name)
                                    else state.toast(tr("No connection: ${f.standIn} couldn't be downloaded", "Нет сети: не удалось скачать ${f.standIn}"))
                                }
                            }
                        }
                    }
                } else {
                    val list = (if (q.isNotEmpty() && PopularGoogleFonts.none { it.lowercase() == q }) listOf(query.trim()) else emptyList()) +
                        PopularGoogleFonts.filter { q.isEmpty() || q in it.lowercase() }
                    items(list.size, key = { list[it] }) { i ->
                        val name = list[i]
                        val have = FontRegistry.names.any { it.equals(name, ignoreCase = true) }
                        var fam by remember(name) { mutableStateOf(FontRegistry.previewCached(name)) }
                        LaunchedEffect(name) {
                            if (fam == null) {
                                kotlinx.coroutines.delay(120) // skip rows that fly past while scrolling
                                fam = FontRegistry.preview(name)
                            }
                        }
                        FontRow(
                            name, fam ?: FontFamily.Default, n?.fontFamily.equals(name, true), i == 0, i == list.lastIndex, loading = fam == null,
                            subtitle = when {
                                busy == name -> tr("Downloading…", "Загрузка…")
                                have -> tr("Downloaded · tap to use", "Загружен · нажмите, чтобы применить")
                                else -> tr("Tap to download and use", "Нажмите, чтобы скачать и применить")
                            },
                            trailing = {
                                when {
                                    busy == name -> app.maket.ui.components.Busy(Modifier, 20.dp)
                                    have -> Icon(Icons.Outlined.Check, null, tint = colors.primary)
                                    else -> Icon(Icons.Outlined.CloudDownload, null, tint = colors.onSurfaceVariant)
                                }
                            },
                        ) {
                            if (have) {
                                applyFamily(FontRegistry.names.first { it.equals(name, true) })
                            } else if (busy == null) {
                                busy = name
                                scope.launch {
                                    val ok = FontRegistry.downloadGoogleFont(name)
                                    busy = null
                                    if (ok) {
                                        val real = FontRegistry.names.firstOrNull { it.equals(name.trim(), true) } ?: name.trim()
                                        applyFamily(real)
                                        state.toast(tr("$real is ready", "$real загружен"))
                                    } else {
                                        state.toast(tr("Couldn't download “$name”. Check the name and your connection.", "Не удалось скачать «$name». Проверьте название и интернет."))
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
        }
    }
}

/** A row of the "On device" tab: a heading, an added family or a built-in font. */
private class DeviceFont(val header: String?, val name: String, val kind: FontKind?) {
    val key: String get() = (if (header != null) "h-" else if (kind != null) "k-" else "f-") + (header ?: name)
    fun shows(family: String?, font: FontKind?): Boolean = header == null && if (kind != null) family == null && font == kind else name == family
}

/** What the "On device" tab lists: the user's own files (the newest on top), the downloaded families, the built-in ones. */
private fun onDevice(q: String): List<DeviceFont> = buildList {
    fun part(title: String, rows: List<DeviceFont>) { if (rows.isNotEmpty()) { add(DeviceFont(title, "", null)); addAll(rows) } }
    val (own, net) = FontRegistry.names.filter { q.isEmpty() || q in it.lowercase() }.partition { FontRegistry.source(it) == FontSource.FILE }
    part(tr("Added by you", "Добавлены вами"), own.map { DeviceFont(null, it, null) })
    part(tr("From Google Fonts", "Из Google Fonts"), net.map { DeviceFont(null, it, null) })
    part(tr("Built in", "Встроенные"), FontKind.entries.filter { q.isEmpty() || q in it.title().lowercase() }.map { DeviceFont(null, it.title(), it) })
}

/** The selected text's weight and style, for the font previews. */
private val LocalFontWeight = androidx.compose.runtime.compositionLocalOf { androidx.compose.ui.text.font.FontWeight.Normal }
private val LocalFontStyle = androidx.compose.runtime.compositionLocalOf { androidx.compose.ui.text.font.FontStyle.Normal }

@Composable
private fun FontRow(
    name: String,
    family: FontFamily,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val outer = 24.dp
    val inner = 6.dp
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = if (first) outer else inner, topEnd = if (first) outer else inner,
        bottomStart = if (last) outer else inner, bottomEnd = if (last) outer else inner,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .listSegment(first, last, colors.surfaceContainer, if (selected) colors.secondaryContainer else null)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val tint by androidx.compose.animation.animateColorAsState(
                when { selected -> colors.onSecondaryContainer; loading -> colors.onSurfaceVariant.copy(alpha = 0.5f); else -> colors.onSurface }, label = "font",
            )
            Text(name, style = MaterialTheme.typography.titleLarge.copy(fontFamily = family, fontWeight = LocalFontWeight.current, fontStyle = LocalFontStyle.current), maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (trailing != null) trailing() else if (selected) Icon(Icons.Outlined.Check, null, tint = colors.onSecondaryContainer)
    }
}


/** Where Apple's SF fonts come from, and a button to add their files. */
@Composable
private fun IosFontsHeader(state: EditorState, scope: kotlinx.coroutines.CoroutineScope, onApply: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    LaunchedEffect(Unit) { IosFonts.ensure() }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(app.maket.ui.theme.rounded(24.dp))
            .background(app.maket.ui.components.sheetCard()).padding(16.dp),
    ) {
        Text(tr("San Francisco and New York", "San Francisco и New York"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            tr(
                "iOS components use SF Pro (Text under 20 pt, Display from 20 pt, like on iPhone). Apple doesn't allow building its fonts into other apps — download them from Apple and add the .otf files (or a .zip of them) here. Until then a very close open font stands in.",
                "Компоненты iOS используют SF Pro (Text до 20 pt, Display от 20 pt, как на iPhone). Apple не разрешает встраивать свои шрифты в другие приложения — скачайте их у Apple и добавьте сюда файлы .otf (или .zip с ними). А пока вместо них показан очень похожий открытый шрифт.",
            ),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = { runCatching { uri.openUri("https://developer.apple.com/fonts/") } }) {
                Text(tr("Apple's fonts", "Шрифты Apple"))
            }
            FilledTonalButton(onClick = {
                scope.launch {
                    val file = pickAnyFile(listOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-otf", "application/zip", "application/octet-stream")) ?: return@launch
                    val added = FontRegistry.import(file.first, file.second)
                    if (added.isEmpty()) state.toast(tr("No .ttf or .otf fonts found in this file", "В файле не нашлось шрифтов .ttf или .otf"))
                    else {
                        state.toast(tr("Added: ${added.joinToString()}", "Добавлено: ${added.joinToString()}"))
                        state.refitTexts()
                        val face = IosFonts.faces.firstOrNull { f -> added.any { it in f.apple } }
                        when {
                            face == null -> onApply(added.first())
                            IosFonts.usesOwn(face) -> onApply(face.name)
                            // A style or two can't carry a whole interface: it is added as a font of its own, and iOS designs stay as they were
                            else -> { IosFonts.ensure(face); onApply(added.first { it in face.apple }) }
                        }
                    }
                }
            }) {
                Icon(Icons.Outlined.FileUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Add SF files", "Добавить файлы SF"))
            }
        }
        // Whose drawing iOS texts are shown in, for the faces with files of the user's
        @Suppress("UNUSED_VARIABLE") val v = FontRegistry.version.value
        IosFonts.faces.filter { IosFonts.hasApple(it) }.forEach { f ->
            Spacer(Modifier.height(12.dp))
            Text(tr("${f.name} in iOS designs", "${f.name} в дизайнах iOS"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            ConnectedToggle(listOf(f.standIn, tr("Your files", "Ваши файлы")), if (IosFonts.usesOwn(f)) 1 else 0, { i ->
                Haptics.play(Haptic.TICK)
                IosFonts.choose(f, i == 1)
                scope.launch { IosFonts.ensure(f); state.refitTexts() }
            }, height = 40.dp)
        }
    }
}
