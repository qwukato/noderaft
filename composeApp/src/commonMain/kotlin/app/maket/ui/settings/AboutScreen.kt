// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.settings

import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.maket.AppInfo
import app.maket.ui.components.SegmentedGroup
import app.maket.ui.components.SegmentedItem
import app.maket.ui.theme.MaketLogo
import app.maket.ui.tr

/** About noderaft: who makes it, where to follow it, where the code is, how to report a problem. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    fun open(url: String) { runCatching { uri.openUri(url) } }
    var timeOpen by remember { mutableStateOf(false) }
    val repo = "https://github.com/${AppInfo.REPO}"
    val link: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = colors.onSurfaceVariant) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            app.maket.ui.components.Tip(tr("Back", "Назад")) { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад")) } }
            Text(tr("About", "О приложении"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // A solid 3D mark: drag to turn it, tap it to make it spin
                app.maket.ui.theme.MaketLogo3D(240.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(AppInfo.NAME, style = MaterialTheme.typography.displaySmall)
                    // Tap the version to copy it (handy for bug reports)
                    val cb = androidx.compose.ui.platform.LocalClipboardManager.current
                    androidx.compose.material3.TextButton(onClick = {
                        cb.setText(androidx.compose.ui.text.AnnotatedString("${AppInfo.NAME} ${AppInfo.VERSION}" + app.maket.platform.graphicsUsed.let { if (it.isEmpty()) "" else " · $it" }))
                        app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
                    }) {
                        Text(tr("Version ${AppInfo.VERSION} · tap to copy", "Версия ${AppInfo.VERSION} · нажмите, чтобы скопировать"), style = MaterialTheme.typography.titleSmall, color = colors.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        tr("Design interfaces on your phone, finish them on your desktop.", "Рисуйте интерфейсы на телефоне, доделывайте на компьютере."),
                        style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 40.dp),
                    )
                }
                SegmentedGroup(title = tr("Authors", "Авторы"), color = colors.surfaceBright) {
                    item {
                        SegmentedItem(
                            "@${AppInfo.TELEGRAM_AUTHOR}", supporting = tr("Idea, design and direction · Telegram", "Идея, дизайн и направление · Telegram"),
                            icon = Icons.Outlined.Person, onClick = { open("https://t.me/${AppInfo.TELEGRAM_AUTHOR}") }, trailing = { link() },
                        )
                    }
                    item {
                        SegmentedItem(
                            "Claude Opus 5.5", supporting = tr("Code, by Anthropic’s AI model", "Код — модель ИИ от Anthropic"),
                            icon = Icons.Outlined.AutoAwesome,
                        )
                    }
                    item {
                        // Co-authors: folded, opened on tap
                        var coOpen by remember { mutableStateOf(false) }
                        val turn by androidx.compose.animation.core.animateFloatAsState(if (coOpen) 180f else 0f, label = "co")
                        SegmentedItem(
                            tr("Co-authors", "Соавторы"), supporting = tr("Who helped make Noderaft", "Кто помогал делать Noderaft"),
                            icon = Icons.Outlined.Group, onClick = { coOpen = !coOpen },
                            trailing = { Icon(Icons.Outlined.ExpandMore, null, Modifier.graphicsLayer { rotationZ = turn }, tint = colors.onSurfaceVariant) },
                            below = {
                                androidx.compose.animation.AnimatedVisibility(
    coOpen,
    // Opens downward in place (the default grows out of a corner, so it looked like it flew in from the side)
    enter = androidx.compose.animation.expandVertically(expandFrom = androidx.compose.ui.Alignment.Top) + androidx.compose.animation.fadeIn(),
    exit = androidx.compose.animation.shrinkVertically(shrinkTowards = androidx.compose.ui.Alignment.Top) + androidx.compose.animation.fadeOut(),
) {
                                    Column(Modifier.padding(top = 8.dp)) {
                                        listOf(
                                            "KvisTheFox" to tr("Design, testing, ideas", "Дизайн, тестирование, идеи"),
                                            "Dro11_dot" to tr("Figma features, testing, ideas", "Функции из Figma, тестирование, идеи"),
                                        ).forEach { (nick, role) ->
                                            Row(
                                                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { open("https://t.me/$nick") }.padding(start = 40.dp, top = 10.dp, bottom = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("@$nick", style = MaterialTheme.typography.titleSmall)
                                                    Text(role, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                                }
                                                link()
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                SegmentedGroup(title = tr("Follow the project", "Следите за проектом"), color = colors.surfaceBright) {
                    item {
                        SegmentedItem(
                            "@${AppInfo.TELEGRAM_CHANNEL}", supporting = tr("Telegram channel: news, previews, polls", "Telegram-канал: новости, превью, опросы"),
                            icon = Icons.Outlined.Campaign, onClick = { open("https://t.me/${AppInfo.TELEGRAM_CHANNEL}") }, trailing = { link() },
                        )
                    }
                    item {
                        SegmentedItem(
                            "GitHub", supporting = "github.com/${AppInfo.REPO}",
                            icon = Icons.Outlined.Code, onClick = { open(repo) }, trailing = { link() },
                        )
                    }
                    item {
                        SegmentedItem(
                            tr("What’s new in ${AppInfo.VERSION}", "Что нового в ${AppInfo.VERSION}"), supporting = tr("Release notes of this version", "Список изменений этой версии"),
                            icon = Icons.Outlined.AutoAwesome, onClick = { open("$repo/releases/tag/v${AppInfo.VERSION}") }, trailing = { link() },
                        )
                    }
                }
                SegmentedGroup(title = tr("Help make it better", "Помогите сделать лучше"), color = colors.surfaceBright) {
                    item {
                        SegmentedItem(
                            tr("Report a problem", "Сообщить об ошибке"), supporting = tr("What happened and how to repeat it", "Что случилось и как это повторить"),
                            icon = Icons.Outlined.BugReport, onClick = { open("$repo/issues/new") }, trailing = { link() },
                        )
                    }
                    item {
                        SegmentedItem(
                            tr("Suggest an idea", "Предложить идею"), supporting = tr("Write to the channel or open an issue", "Напишите в канал или создайте issue"),
                            icon = Icons.Outlined.Lightbulb, onClick = { open("https://t.me/${AppInfo.TELEGRAM_CHANNEL}") }, trailing = { link() },
                        )
                    }
                }
                SegmentedGroup(title = tr("Made with", "Сделано с помощью"), color = colors.surfaceBright) {
                    item { SegmentedItem("Kotlin · Compose Multiplatform", supporting = tr("One codebase for Android, iPhone, Windows and Linux", "Одна кодовая база: Android, iPhone, Windows и Linux"), icon = Icons.Outlined.Widgets) }
                    item { SegmentedItem("Material 3", supporting = tr("Components, motion and Material Symbols icons", "Компоненты, анимации и иконки Material Symbols"), icon = Icons.Outlined.Palette) }
                    item { SegmentedItem("Google Fonts", supporting = tr("Fonts you can download in Resources", "Шрифты, которые можно скачать в «Ресурсах»"), icon = Icons.Outlined.FontDownload, onClick = { open("https://fonts.google.com") }) }
                }
                SegmentedGroup(title = tr("License", "Лицензия"), color = colors.surfaceBright) {
                    item {
                        SegmentedItem(
                            "GNU GPL v3.0", supporting = tr("Free and open source. Forks must stay open under GPL-3.0, keep the authors and use their own name.",
                                "Свободное ПО с открытым кодом. Форки обязаны оставаться открытыми под GPL-3.0, сохранять авторов и брать своё название."),
                            icon = Icons.Outlined.Gavel, onClick = { open("$repo/blob/main/LICENSE") }, trailing = { link() },
                        )
                    }
                    item {
                        SegmentedItem(
                            tr("Notice and additional terms", "Условия и дополнения"), supporting = tr("Attribution, the Noderaft name and logo", "Авторство, название и логотип Noderaft"),
                            icon = Icons.Outlined.Description, onClick = { open("$repo/blob/main/NOTICE.md") }, trailing = { link() },
                        )
                    }
                    item {
                        SegmentedItem(
                            tr("Third-party licenses", "Сторонние лицензии"), supporting = "Material Symbols, Phosphor, Framework7 Icons, AndroidLiquidGlass…",
                            icon = Icons.Outlined.Widgets, onClick = { open("$repo/blob/main/THIRD_PARTY_NOTICES.md") }, trailing = { link() },
                        )
                    }
                }
                // A compact footer: name, version, what it is
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 40.dp)) {
                    val spent = (if (app.maket.data.TimeSpent.guessed) "≈ " else "") + app.maket.data.TimeSpent.hours(app.maket.data.TimeSpent.total)
                    Text(
                        tr("You have spent $spent in ${AppInfo.NAME}", "Вы провели в ${AppInfo.NAME} $spent"),
                        style = MaterialTheme.typography.titleSmall, color = colors.primary, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 6.dp).clip(app.maket.ui.theme.rounded(16.dp)).clickable { timeOpen = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                    if (timeOpen) TimeDialog { timeOpen = false }
                    Text("${AppInfo.NAME} ${AppInfo.VERSION}", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    // (what draws the window: the first thing to know when it is slow)
                    if (app.maket.platform.graphicsUsed.isNotEmpty()) Text(tr("Graphics: ", "Графика: ") + app.maket.platform.graphicsUsed, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Text("© 2026 qwukato · GPL-3.0", style = MaterialTheme.typography.labelSmall, color = colors.outline)
                    Text(
                        tr("Free · no account · works offline · files stay on your device", "Бесплатно · без аккаунта · без сети · файлы остаются на устройстве"),
                        style = MaterialTheme.typography.labelSmall, color = colors.outline, textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
