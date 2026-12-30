// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.maket.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import app.maket.ui.components.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import app.maket.model.title
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.SwipeUp
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.maket.ui.theme.listSegment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.editor.FontRegistry
import app.maket.editor.PaletteStore
import app.maket.editor.PopularGoogleFonts
import app.maket.editor.toColor
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.FloatingSheet
import app.maket.ui.components.PixelTopBar
import app.maket.ui.components.RenameDialog
import app.maket.ui.components.SegmentedGroup
import app.maket.ui.components.SegmentedItem
import app.maket.ui.tr
import kotlinx.coroutines.launch

/**
 * Things every file shares: your fonts and your colour palettes, in one place.
 */
@Composable
fun ResourcesTab(bottom: Dp, onCreate: (app.maket.model.DocTemplate) -> Unit = {}) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var googleOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Int?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { FontRegistry.ensure(); PaletteStore.ensure(); app.maket.editor.StyleLibrary.ensure() }
    var packMsg by remember { mutableStateOf<String?>(null) }
    var styleMenu by remember { mutableStateOf<String?>(null) }
    var renamingStyle by remember { mutableStateOf<app.maket.model.SavedStyle?>(null) }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = app.maket.ui.theme.pageColor(),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = { PixelTopBar(tr("Resources", "Ресурсы"), null, scroll) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                tr("Fonts, icons and palettes here are available in every file.", "Шрифты, иконки и палитры отсюда доступны во всех файлах."),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
            )
            // ---- Presets to share
            SegmentedGroup(title = tr("Share with friends", "Поделиться с друзьями"), color = colors.surfaceBright) {
                item {
                    SegmentedItem(
                        tr("Preset pack", "Набор пресетов"),
                        supporting = tr(
                            "Your library styles and palettes in one file. Send it in any chat — your friend imports it here.",
                            "Стили из библиотеки и палитры одним файлом. Отправьте в любой чат — друг откроет его здесь.",
                        ),
                        icon = Icons.Outlined.Share,
                        below = {
                            app.maket.editor.PresetShareRow(
                                pack = {
                                    app.maket.editor.PresetPack(
                                        name = tr("Noderaft presets", "Пресеты Noderaft"),
                                        styles = app.maket.editor.StyleLibrary.styles.toList(),
                                        palettes = PaletteStore.palettes.filter { it.colors.isNotEmpty() },
                                    )
                                },
                                onDone = { packMsg = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            packMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.primary, modifier = Modifier.padding(top = 8.dp)) }
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            // ---- Style library
            SegmentedGroup(title = tr("Style library", "Библиотека стилей"), color = colors.surfaceBright) {
                val lib = app.maket.editor.StyleLibrary.styles.toList()
                item {
                    SegmentedItem(
                        if (lib.isEmpty()) tr("No styles yet", "Пока нет стилей") else tr("${lib.size} styles in every file", "Стилей во всех файлах: ${lib.size}"),
                        supporting = tr(
                            "In a file: Styles → hold a style → Add to library. Imported packs land here too.",
                            "В файле: Стили → удерживайте стиль → «В библиотеку». Сюда же попадают импортированные наборы.",
                        ),
                        icon = Icons.Outlined.Palette,
                        below = if (lib.isEmpty()) null else ({
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                lib.forEach { st ->
                                    Box(Modifier.width(92.dp)) {
                                        app.maket.editor.StyleTile(st.name, st.look, enabled = true, onLongClick = { styleMenu = st.id }) { styleMenu = st.id }
                                        app.maket.ui.components.DropdownMenu(styleMenu == st.id, { styleMenu = null }, shape = RoundedCornerShape(16.dp)) {
                                            app.maket.ui.components.DropdownMenuItem(text = { Text(tr("Rename", "Переименовать")) }, onClick = { styleMenu = null; renamingStyle = st })
                                            app.maket.ui.components.DropdownMenuItem(
                                                text = { Text(tr("Remove", "Удалить"), color = colors.error) },
                                                onClick = { styleMenu = null; app.maket.editor.StyleLibrary.remove(st.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            // ---- One's own icons
            SegmentedGroup(title = tr("My icons", "Мои иконки"), color = colors.surfaceBright) {
                item {
                    var said by remember { mutableStateOf<String?>(null) }
                    SegmentedItem(
                        tr("Your own icons", "Свои иконки"),
                        supporting = tr("SVG, PNG or JPG, also in a .zip. In a file they are in the library, on the Icons tab.", "SVG, PNG или JPG, можно в .zip. В файле они в библиотеке, во вкладке «Иконки»."),
                        icon = app.maket.ui.icons.MaketIcons.Icons,
                        below = {
                            app.maket.editor.MyIconsShelf { said = it }
                            said?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.primary, modifier = Modifier.padding(top = 8.dp)) }
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            // ---- Fonts
            SegmentedGroup(title = tr("Fonts", "Шрифты"), color = colors.surfaceBright) {
                item {
                    SegmentedItem(
                        tr("Download from Google Fonts", "Скачать из Google Fonts"),
                        supporting = tr("Thousands of free families", "Тысячи бесплатных шрифтов"),
                        icon = Icons.Outlined.CloudDownload,
                        onClick = { Haptics.play(Haptic.CLICK); googleOpen = true },
                    )
                }
                item {
                    SegmentedItem(
                        tr("Import a font file", "Импортировать файл"),
                        supporting = tr(".ttf, .otf or a .zip with fonts", ".ttf, .otf или .zip со шрифтами"),
                        icon = Icons.Outlined.FileOpen,
                        onClick = {
                            scope.launch {
                                val f = app.maket.platform.pickAnyFile(listOf("font/ttf", "font/otf", "application/zip", "application/octet-stream")) ?: return@launch
                                val added = FontRegistry.import(f.first, f.second)
                                message = if (added.isEmpty()) tr("No fonts found in this file", "В файле нет шрифтов")
                                else tr("Added: ${added.joinToString()}", "Добавлено: ${added.joinToString()}")
                            }
                        },
                    )
                }
                FontRegistry.names.forEach { name ->
                    item {
                        val fam = FontRegistry.family(name)
                        val n = FontRegistry.weights(name)?.size ?: 1
                        SegmentedItem(
                            name,
                            supporting = tr("$n styles", "Начертаний: $n"),
                            leading = {
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text("Aa", fontFamily = fam ?: FontFamily.Default, style = MaterialTheme.typography.titleMedium, color = colors.onSecondaryContainer)
                                }
                            },
                            trailing = {
                                IconButton(onClick = { Haptics.play(Haptic.CLICK); FontRegistry.remove(name) }) {
                                    Icon(Icons.Outlined.Delete, tr("Remove", "Удалить"), tint = colors.onSurfaceVariant)
                                }
                            },
                        )
                    }
                }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.primary, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
            }
            Spacer(Modifier.height(24.dp))
            FontPairings()
            Spacer(Modifier.height(24.dp))
            // ---- Palettes
            SegmentedGroup(title = tr("Palettes", "Палитры"), color = colors.surfaceBright) {
                item {
                    SegmentedItem(
                        tr("New palette", "Новая палитра"),
                        supporting = tr("Add colours to it from the colour picker", "Цвета добавляются из выбора цвета"),
                        icon = Icons.Outlined.Add,
                        onClick = { Haptics.play(Haptic.CLICK); PaletteStore.create("") },
                    )
                }
                PaletteStore.palettes.forEachIndexed { i, p ->
                    item {
                        SegmentedItem(
                            p.name,
                            supporting = if (p.colors.isEmpty()) tr("Empty", "Пустая") else null,
                            onClick = { renaming = i },
                            leading = {
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Palette, null, tint = colors.onSurfaceVariant)
                                }
                            },
                            trailing = {
                                IconButton(onClick = { Haptics.play(Haptic.CLICK); PaletteStore.delete(i) }) {
                                    Icon(Icons.Outlined.Delete, tr("Delete", "Удалить"), tint = colors.onSurfaceVariant)
                                }
                            },
                            below = if (p.colors.isEmpty()) null else ({
                                Row(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(12.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    p.colors.take(12).forEach { c -> Box(Modifier.weight(1f).fillMaxSize().background(c.toColor())) }
                                }
                            }),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            ReadyPalettes()
            Spacer(Modifier.height(24.dp))
            SizesSection(onCreate)
            Spacer(Modifier.height(24.dp))
            QuickGuide()
            Spacer(Modifier.height(bottom + 24.dp))
        }
    }
    renamingStyle?.let { st ->
        RenameDialog(tr("Rename style", "Переименовать стиль"), st.name, onConfirm = { app.maket.editor.StyleLibrary.rename(st.id, it); renamingStyle = null }, onDismiss = { renamingStyle = null })
    }
    renaming?.let { i ->
        val p = PaletteStore.palettes.getOrNull(i)
        if (p == null) renaming = null
        else RenameDialog(tr("Rename palette", "Переименовать палитру"), p.name, onConfirm = { PaletteStore.rename(i, it); renaming = null }, onDismiss = { renaming = null })
    }
    if (googleOpen) GoogleFontsSheet { googleOpen = false }
}

/** Search Google Fonts, see each family in its own face, download with one tap. */
@Composable
private fun GoogleFontsSheet(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val status = remember { mutableStateMapOf<String, Int>() } // 1 = downloading, 2 = done, 3 = failed
    FloatingSheet(onDismissRequest = onDismiss) {
        Text("Google Fonts", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, bottom = 12.dp))
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(colors.surfaceContainerHighest).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(tr("Family name, e.g. Inter", "Название, например Inter"), color = colors.onSurfaceVariant)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary), modifier = Modifier.fillMaxWidth())
            }
        }
        val q = query.trim()
        val list = buildList {
            if (q.isNotEmpty() && PopularGoogleFonts.none { it.equals(q, true) }) add(q)
            addAll(PopularGoogleFonts.filter { q.isEmpty() || it.contains(q, true) })
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(list.size, key = { list[it] }) { i ->
                val name = list[i]
                var fam by remember(name) { mutableStateOf(FontRegistry.previewCached(name)) }
                LaunchedEffect(name) { if (fam == null) { kotlinx.coroutines.delay(120); fam = FontRegistry.preview(name) } }
                val st = status[name] ?: if (name in FontRegistry.names) 2 else 0
                val first = i == 0
                val last = i == list.lastIndex
                Row(
                    Modifier.fillMaxWidth().height(60.dp)
                        .listSegment(first, last, colors.surfaceContainer)
                        .clickable(enabled = st == 0 || st == 3) {
                            Haptics.play(Haptic.CLICK)
                            status[name] = 1
                            scope.launch { status[name] = if (FontRegistry.downloadGoogleFont(name)) 2 else 3 }
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, fontFamily = fam ?: FontFamily.Default, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    when (st) {
                        1 -> app.maket.ui.components.Busy(Modifier, 20.dp)
                        2 -> Icon(Icons.Outlined.CheckCircle, tr("Installed", "Установлен"), tint = colors.primary)
                        3 -> Text(tr("Not found", "Не найден"), style = MaterialTheme.typography.labelMedium, color = colors.error)
                        else -> Icon(Icons.Outlined.CloudDownload, tr("Download", "Скачать"), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}


/** Heading + body font pairs that work together (all with Cyrillic); one tap downloads both. */
private val Pairings = listOf(
    "Unbounded" to "Manrope", "Playfair Display" to "Inter", "Montserrat" to "Lora", "PT Serif" to "PT Sans",
    "Rubik" to "Nunito", "Raleway" to "Roboto", "Comfortaa" to "Open Sans", "Oswald" to "Roboto Slab",
    "Golos Text" to "Onest", "Exo 2" to "IBM Plex Sans",
)

@Composable
private fun FontPairings() {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val busy = remember { mutableStateMapOf<String, Boolean>() }
    SegmentedGroup(title = tr("Font pairings", "Пары шрифтов"), color = colors.surfaceBright) {
        Pairings.forEach { (head, body) ->
            item {
                val key = "$head+$body"
                var hf by remember(head) { mutableStateOf(FontRegistry.previewCached(head)) }
                var bf by remember(body) { mutableStateOf(FontRegistry.previewCached(body)) }
                LaunchedEffect(head, body) {
                    if (hf == null) hf = FontRegistry.preview(head)
                    if (bf == null) bf = FontRegistry.preview(body)
                }
                val installed = head in FontRegistry.names && body in FontRegistry.names
                SegmentedItem(
                    head, supporting = tr("with $body", "с $body"),
                    leading = {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.tertiaryContainer), contentAlignment = Alignment.Center) {
                            Text("Aa", fontFamily = hf ?: FontFamily.Default, style = MaterialTheme.typography.titleMedium, color = colors.onTertiaryContainer)
                        }
                    },
                    below = {
                        Column {
                            Text(tr("Big idea", "Большая идея"), fontFamily = hf ?: FontFamily.Default, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                            Text(
                                tr("Body text reads easily and stays calm next to the heading.", "Основной текст читается легко и не спорит с заголовком."),
                                fontFamily = bf ?: FontFamily.Default, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                            )
                        }
                    },
                    trailing = {
                        when {
                            busy[key] == true -> app.maket.ui.components.Busy(Modifier, 20.dp)
                            installed -> Icon(Icons.Outlined.CheckCircle, tr("Installed", "Установлены"), tint = colors.primary)
                            else -> IconButton(onClick = {
                                Haptics.play(Haptic.CLICK)
                                busy[key] = true
                                scope.launch {
                                    if (head !in FontRegistry.names) FontRegistry.downloadGoogleFont(head)
                                    if (body !in FontRegistry.names) FontRegistry.downloadGoogleFont(body)
                                    busy[key] = false
                                }
                            }) { Icon(Icons.Outlined.CloudDownload, tr("Download both", "Скачать оба"), tint = colors.onSurfaceVariant) }
                        }
                    },
                )
            }
        }
    }
}

/** Curated palettes, one tap to keep. */
private val ReadyMade = listOf(
    "Lavender" to listOf(0xFF21005DL, 0xFF4F378BL, 0xFF6750A4L, 0xFF9A82DBL, 0xFFD0BCFFL, 0xFFEADDFFL, 0xFFF6EDFFL),
    "Sunset" to listOf(0xFF355070L, 0xFF6D597AL, 0xFFB56576L, 0xFFE56B6FL, 0xFFEAAC8BL),
    "Ocean" to listOf(0xFF03045EL, 0xFF0077B6L, 0xFF00B4D8L, 0xFF90E0EFL, 0xFFCAF0F8L),
    "Forest" to listOf(0xFF283618L, 0xFF606C38L, 0xFFFEFAE0L, 0xFFDDA15EL, 0xFFBC6C25L),
    "Pastel" to listOf(0xFFFFADADL, 0xFFFFD6A5L, 0xFFFDFFB6L, 0xFFCAFFBFL, 0xFF9BF6FFL, 0xFFA0C4FFL, 0xFFBDB2FFL, 0xFFFFC6FFL),
    "Neon night" to listOf(0xFF0D0221L, 0xFF261447L, 0xFFFF3864L, 0xFF2DE2E6L, 0xFFF6019DL),
    "Earth" to listOf(0xFF582F0EL, 0xFF7F4F24L, 0xFF936639L, 0xFFA68A64L, 0xFFB6AD90L, 0xFFC2C5AAL),
    "Greys" to listOf(0xFF111111L, 0xFF2B2B2BL, 0xFF555555L, 0xFF8A8A8AL, 0xFFC4C4C4L, 0xFFE8E8E8L, 0xFFF7F7F7L),
)

@Composable
private fun ReadyPalettes() {
    val colors = MaterialTheme.colorScheme
    SegmentedGroup(title = tr("Ready-made palettes", "Готовые палитры"), color = colors.surfaceBright) {
        ReadyMade.forEach { (name, cs) ->
            item {
                val have = PaletteStore.palettes.any { it.name == name && it.colors == cs }
                SegmentedItem(
                    name,
                    onClick = if (have) null else ({ Haptics.play(Haptic.CONFIRM); PaletteStore.addPalette(app.maket.editor.UserPalette(name, cs)) }),
                    below = {
                        Row(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(14.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            cs.forEach { c -> Box(Modifier.weight(1f).fillMaxSize().background(c.toColor())) }
                        }
                    },
                    trailing = {
                        if (have) Icon(Icons.Outlined.CheckCircle, tr("Added", "Добавлена"), tint = colors.primary)
                        else Icon(Icons.Outlined.Add, tr("Add", "Добавить"), tint = colors.onSurfaceVariant)
                    },
                )
            }
        }
    }
}

/** Every common frame size; a tap starts a new design with it. */
@Composable
private fun SizesSection(onCreate: (app.maket.model.DocTemplate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    SegmentedGroup(title = tr("Sizes — tap to start", "Размеры — нажмите, чтобы начать"), color = colors.surfaceBright) {
        app.maket.model.PresetGroup.entries.forEach { g ->
            val list = app.maket.model.FramePresets.filter { it.group == g }
            if (list.isEmpty()) return@forEach
            item {
                SegmentedItem(
                    g.title(),
                    below = {
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            list.forEach { p ->
                                androidx.compose.material3.Surface(
                                    onClick = {
                                        Haptics.play(Haptic.CLICK)
                                        val kind = when (g) {
                                            app.maket.model.PresetGroup.PHONE -> app.maket.model.TemplateKind.PHONE
                                            app.maket.model.PresetGroup.TABLET -> app.maket.model.TemplateKind.TABLET
                                            app.maket.model.PresetGroup.DESKTOP -> app.maket.model.TemplateKind.DESKTOP
                                            app.maket.model.PresetGroup.SOCIAL -> app.maket.model.TemplateKind.POST
                                            app.maket.model.PresetGroup.PRINT -> app.maket.model.TemplateKind.POSTER
                                            app.maket.model.PresetGroup.OTHER -> app.maket.model.TemplateKind.SLIDES
                                        }
                                        onCreate(app.maket.model.DocTemplate(kind, p))
                                    },
                                    shape = RoundedCornerShape(12.dp), color = colors.surfaceContainerHigh,
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text(p.title(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                        Text("${p.w.toInt()} × ${p.h.toInt()}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

/** The handful of things worth knowing on day one. */
@Composable
private fun QuickGuide() {
    val colors = MaterialTheme.colorScheme
    val tips = if (app.maket.platform.isDesktopPlatform) listOf(
        Icons.Outlined.TouchApp to (tr("Ctrl+wheel to zoom, wheel or Space+drag to move", "Ctrl+колёсико — масштаб, колёсико или Пробел+перетаскивание — двигать холст")),
        Icons.AutoMirrored.Outlined.Undo to (tr("Ctrl+Z to undo, Ctrl+Shift+Z to redo", "Ctrl+Z — отмена, Ctrl+Shift+Z — повтор")),
        Icons.Outlined.PanTool to (tr("Right-click a layer for every action", "Правая кнопка по слою — все действия")),
        Icons.Outlined.SwipeUp to (tr("Ctrl+/ finds any command", "Ctrl+/ — найти любую команду")),
    ) else listOf(
        Icons.Outlined.TouchApp to (tr("Pinch to zoom, drag with two fingers to move", "Щипок — масштаб, два пальца — двигать холст")),
        Icons.AutoMirrored.Outlined.Undo to (tr("Tap with two fingers to undo", "Касание двумя пальцами — отмена")),
        Icons.Outlined.PanTool to (tr("Hold a layer for every action", "Удерживайте слой — все действия")),
        Icons.Outlined.SwipeUp to (tr("Swipe up on the bottom bar for properties", "Свайп вверх по нижней панели — свойства")),
    ) + listOf(
        Icons.Outlined.Palette to (tr("Styles: save a look once, reuse it anywhere", "Стили: сохраните вид один раз и применяйте где угодно")),
        Icons.Outlined.Code to (tr("Dev mode turns a frame into a web page", "Режим разработчика превращает фрейм в веб-страницу")),
    )
    SegmentedGroup(title = tr("Quick guide", "Коротко о главном"), color = colors.surfaceBright) {
        tips.forEach { (icon, text) -> item { SegmentedItem(text, icon = icon) } }
    }
}
