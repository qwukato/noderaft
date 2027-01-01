// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.LightMode
import app.maket.ui.components.ConnectedToggle
import app.maket.ui.components.SegmentedGroup
import app.maket.ui.components.SegmentedItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import app.maket.data.AppSettings
import app.maket.platform.PlatformBackHandler
import app.maket.platform.supportsDynamicColor
import app.maket.ui.theme.MaketLogo
import app.maket.ui.theme.ThemeMode
import app.maket.ui.AppLanguage
import app.maket.ui.tr
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.FormatSize
import kotlin.math.roundToInt
import androidx.compose.material.icons.outlined.Vibration

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    /** Null when settings are a tab of the home screen: no back button then. */
    onBack: (() -> Unit)?,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var uiScaleDraft by remember(settings.uiScale) { mutableStateOf(settings.uiScale) }
    var about by remember { mutableStateOf(false) }
    var barSetup by remember { mutableStateOf(false) }
    if (barSetup) app.maket.editor.BarSetupSheet(null, settings, onChange) { barSetup = false }
    app.maket.editor.FullScreenPage(about, onBack = { about = false }) { AboutScreen { about = false } }
    if (onBack != null) PlatformBackHandler(true, onBack)
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = app.maket.ui.theme.pageColor(),
        contentWindowInsets = if (onBack == null) androidx.compose.foundation.layout.WindowInsets(0) else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
        topBar = { app.maket.ui.components.PixelTopBar(tr("Settings", "Настройки"), onBack, scroll) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Spacer(Modifier.height(0.dp))
                UpdateCard(onOpen = { about = true })
                SegmentedGroup(color = MaterialTheme.colorScheme.surfaceBright, title = tr("Appearance", "Оформление")) {
                    item {
                        SegmentedItem(tr("Theme", "Тема"), icon = Icons.Outlined.DarkMode, below = {
                            val opts = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                            ConnectedToggle(
                                listOf(tr("System", "Системная"), tr("Light", "Светлая"), tr("Dark", "Тёмная")),
                                opts.indexOf(settings.theme),
                                { onChange(settings.copy(theme = opts[it])) },
                                icons = listOf(Icons.Outlined.BrightnessAuto, Icons.Outlined.LightMode, Icons.Outlined.DarkMode),
                            )
                        })
                    }
                    item {
                        SegmentedItem(tr("Language", "Язык"), icon = Icons.Outlined.Language, below = {
                            val opts = listOf(AppLanguage.EN, AppLanguage.RU)
                            ConnectedToggle(listOf("English", "Русский"), opts.indexOf(settings.language), { onChange(settings.copy(language = opts[it])) })
                        })
                    }
                    item {
                        SegmentedItem(
                            tr("Interface size", "Размер интерфейса"),
                            supporting = tr("Make buttons and text smaller or larger", "Кнопки и текст меньше или крупнее"),
                            icon = Icons.Outlined.FormatSize,
                            trailing = {
                                Text("${(uiScaleDraft * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            },
                            below = {
                                // The whole UI rescales, so the value is applied when the finger lifts — the slider never jumps away
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("A", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    androidx.compose.material3.Slider(
                                        value = uiScaleDraft,
                                        onValueChange = { uiScaleDraft = it },
                                        onValueChangeFinished = { onChange(settings.copy(uiScale = (uiScaleDraft * 100).roundToInt() / 100f)) },
                                        valueRange = 0.75f..1.3f,
                                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                    )
                                    Text("A", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                        )
                    }
                    if (supportsDynamicColor) {
                        item {
                            SwitchRowItem(
                                Icons.Outlined.Palette,
                                if (app.maket.platform.isDesktopPlatform) tr("Accent colour", "Акцентный цвет") else tr("Wallpaper colors", "Цвета обоев"),
                                if (app.maket.platform.isDesktopPlatform) tr("Use the ${app.maket.platform.systemName} accent colour for the app and new layers instead of lavender", "Брать акцентный цвет ${app.maket.platform.systemName} для приложения и новых объектов вместо лавандового")
                                else tr("Use Material You colors from your wallpaper for the app and new layers instead of lavender", "Брать цвета из обоев (Material You) для приложения и новых объектов вместо лавандовой темы"),
                                settings.dynamicColor,
                            ) { onChange(settings.copy(dynamicColor = it)) }
                        }
                    }
                    // Last in Appearance: which design the whole interface follows
                    item {
                        SegmentedItem(
                            tr("Interface design", "Дизайн интерфейса"),
                            supporting = if (settings.expressiveUi) tr("Bolder shapes, connected button groups, floating toolbars and springy motion", "Выразительные формы, соединённые группы кнопок, плавающие панели и пружинная анимация")
                                else tr("Strict and calm: standard app bars, segmented buttons, lists and cards", "Строгий и спокойный: обычные панели, сегментированные кнопки, списки и карточки"),
                            icon = Icons.Outlined.AutoAwesome,
                            below = {
                                ConnectedToggle(
                                    listOf("Material 3", "M3 Expressive"),
                                    if (settings.expressiveUi) 1 else 0,
                                    { onChange(settings.copy(expressiveUi = it == 1)) },
                                )
                            },
                        )
                    }
                }
                SegmentedGroup(color = MaterialTheme.colorScheme.surfaceBright, title = tr("Editor", "Редактор")) {
                    item {
                        SegmentedItem(
                            tr("Bottom bar", "Нижняя панель"),
                            supporting = tr("Choose its buttons and their order, add as many as you like", "Выберите кнопки и их порядок, добавьте сколько нужно"),
                            icon = Icons.Outlined.Tune,
                            onClick = { barSetup = true },
                            trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        )
                    }
                    item {
                        SwitchRowItem(Icons.Outlined.Straighten, tr("Magnet", "Магнит"), tr("Snap to edges, centers, points, 45° angles and square sizes", "Привязка к краям, центрам, точкам, углам 45° и квадрату"), settings.smartGuides) {
                            onChange(settings.copy(smartGuides = it))
                        }
                    }
                    item {
                        SwitchRowItem(Icons.Outlined.GridOn, tr("Snap to pixels", "Привязка к пикселям"), tr("Positions and sizes snap to whole pixels", "Координаты и размеры округляются до целых"), settings.snapToPixels) {
                            onChange(settings.copy(snapToPixels = it))
                        }
                    }
                    item {
                        SwitchRowItem(Icons.Outlined.Tag, tr("Frame names", "Названия фреймов"), tr("Show labels above frames on the canvas", "Подписи над фреймами на холсте"), settings.showFrameNames) {
                            onChange(settings.copy(showFrameNames = it))
                        }
                    }
                    item {
                        SwitchRowItem(Icons.Outlined.Lightbulb, tr("Tips", "Подсказки"), tr("Turns off every tip at once: tools, gestures, explanations in properties", "Выключает сразу все подсказки: по инструментам, жестам и пояснения в свойствах"), settings.showHints) {
                            onChange(settings.copy(showHints = it))
                        }
                    }
                    item {
                        val again = settings.lesson > app.maket.editor.Lesson.ALL
                        SegmentedItem(
                            tr("First steps", "Первые шаги"),
                            supporting = if (again) tr("Go through the five steps on the canvas again", "Пройти пять шагов на холсте ещё раз") else tr("They are waiting on the canvas", "Ждут вас на холсте"),
                            leading = { Icon(Icons.Outlined.School, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { onChange(settings.copy(lesson = 0, showHints = true, motionCoachDone = false)) },
                        )
                    }
                    // A computer doesn't vibrate
                    if (!app.maket.platform.isDesktopPlatform) item {
                        SwitchRowItem(Icons.Outlined.Vibration, tr("Haptic feedback", "Виброотклик"), tr("Gentle vibration when you select, snap and create", "Лёгкая вибрация при выборе, привязке и создании"), settings.haptics) {
                            onChange(settings.copy(haptics = it))
                        }
                    }
                    if (app.maket.platform.LocalWeb.here) item {
                        SwitchRowItem(Icons.Outlined.Memory, tr("Access for AI (MCP)", "Доступ для ИИ (MCP)"), if (app.maket.platform.isDesktopPlatform) tr("Claude, Cursor and others see the open design and change it", "Claude, Cursor и другие видят открытый проект и меняют его") else tr("Claude, Cursor and others on a computer in the same Wi-Fi see the open design and change it", "Claude, Cursor и другие на компьютере в той же сети Wi-Fi видят открытый проект и меняют его"), settings.mcp) { on ->
                            onChange(settings.copy(mcp = on, mcpKey = settings.mcpKey.ifEmpty { app.maket.mcp.Mcp.newKey() }))
                        }
                    }
                    if (settings.mcp) app.maket.mcp.Mcp.address?.let { at -> item {
                        val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                        var copied by remember(at) { mutableStateOf(false) }
                        SegmentedItem(
                            if (copied) tr("Copied", "Скопировано") else tr("Copy the address", "Скопировать адрес"),
                            supporting = tr("Add it to the AI as an HTTP server. Don’t share it: the key is in it. ", "Добавьте его в ИИ как HTTP-сервер. Никому не давайте: в нём ключ. ") + at.substringBefore("/mcp"),
                            leading = { Icon(if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString(at)); copied = true },
                        )
                    } }
                }
                SegmentedGroup(color = MaterialTheme.colorScheme.surfaceBright, title = tr("About", "О приложении")) {
                    item {
                        SegmentedItem(
                            tr("About ${app.maket.AppInfo.NAME}", "О ${app.maket.AppInfo.NAME}"),
                            supporting = tr("Author, Telegram channel, GitHub, reporting a problem", "Автор, Telegram-канал, GitHub, сообщить об ошибке"),
                            leading = { MaketLogo(40.dp) },
                            onClick = { about = true },
                            trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        )
                    }
                    item {
                        SegmentedItem(
                            tr("Where files are stored", "Где хранятся файлы"),
                            supporting = if (app.maket.platform.isDesktopPlatform) (if (app.maket.platform.systemName == "Windows") tr("Designs save automatically on this computer. Exports go to the Pictures\\noderaft folder.", "Макеты сохраняются автоматически на компьютере. Экспорт — в папку Изображения\\noderaft.") else tr("Designs save automatically on this computer. Exports go to the noderaft folder in Pictures.", "Макеты сохраняются автоматически на компьютере. Экспорт — в папку noderaft в «Изображениях».")) else if (app.maket.platform.systemName == "iOS") tr("Designs save automatically on this device. Exports go to the Files app, folder Noderaft; pictures also to Photos.", "Макеты сохраняются автоматически на устройстве. Экспорт — в приложении «Файлы», папка Noderaft; картинки ещё и в «Фото».") else tr("Designs save automatically on this device. Exports go to Pictures/noderaft or Downloads/noderaft.", "Макеты сохраняются автоматически на устройстве. Экспорт — в Pictures/noderaft или Загрузки/noderaft."),
                            icon = Icons.Outlined.Info,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp + bottomPadding))
            }
        }
    }
}

@Composable
private fun SwitchRowItem(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SegmentedItem(
        title, supporting = subtitle, icon = icon,
        onClick = { onChange(!checked) },
        haptic = if (checked) app.maket.ui.Haptic.TOGGLE_OFF else app.maket.ui.Haptic.TOGGLE_ON,
        trailing = { app.maket.ui.components.AppSwitch(checked = checked, onCheckedChange = { onChange(it) }) },
    )
}

@Composable
private fun Group(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SwitchItem(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); onChange(it) }) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@Suppress("unused")
@Composable
private fun RowSpacer() = Row { Spacer(Modifier.width(8.dp)) }
