// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.settings

import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.AppInfo
import app.maket.data.Updates
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.theme.MaketLogo
import app.maket.ui.tr
import kotlinx.coroutines.launch

/**
 * Settings card for updates: the new version with a short list of what's new and one button that gets it;
 * when there's nothing new, the current version with a "check" button.
 */
@Composable
fun UpdateCard(onOpen: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val u = Updates.latest
    val available = Updates.available
    // Tapping the card opens About; its own buttons (check, update) still work on their own
    Surface(
        onClick = { Haptics.play(Haptic.CLICK); onOpen() },
        // Material 3: a filled card (large 16 dp corners, like the setting groups below it); primary container
        // when there's an update
        shape = if (app.maket.ui.theme.isExpressive) RoundedCornerShape(28.dp) else MaterialTheme.shapes.large,
        color = if (available) colors.primaryContainer else if (app.maket.ui.theme.isExpressive) colors.surfaceBright else colors.surfaceContainer,
        contentColor = if (available) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val e = app.maket.ui.theme.isExpressive
                // Expressive: the mark on a shape that keeps turning slowly
                if (e) app.maket.ui.components.BreathingShape(app.maket.ui.components.UiShapes.Cookie9, if (available) colors.primary else colors.primaryContainer, Modifier.size(72.dp)) { MaketLogo(38.dp) }
                else MaketLogo(40.dp)
                Column(Modifier.weight(1f).padding(start = if (e) 16.dp else 14.dp)) {
                    Text(
                        if (available) tr("Update available", "Доступно обновление") else "${AppInfo.NAME} ${AppInfo.VERSION}",
                        style = if (e) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        when {
                            available -> "${AppInfo.VERSION}  →  ${u!!.version}"
                            Updates.checking -> tr("Checking for updates…", "Проверяем обновления…")
                            Updates.failed && u == null -> tr("Couldn’t check — no connection?", "Не удалось проверить — нет сети?")
                            else -> tr("You have the latest version", "У вас последняя версия")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (available) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
                    )
                }
                if (!available) {
                    if (Updates.checking) { if (e) app.maket.ui.components.ExpressiveLoadingIndicator(Modifier.size(52.dp), 34.dp) else app.maket.ui.components.Busy(Modifier, 24.dp) }
                    else if (e) app.maket.ui.components.HeroTile(Icons.Outlined.Refresh, tr("Check for updates", "Проверить обновления"), size = 52.dp) { Haptics.play(Haptic.TICK); scope.launch { Updates.check() } }
                    else IconButton(onClick = { Haptics.play(Haptic.TICK); scope.launch { Updates.check() } }) {
                        Icon(Icons.Outlined.Refresh, tr("Check for updates", "Проверить обновления"))
                    }
                }
            }
            // Up to date: what this version brought, one tap away
            if (!available && u != null && u.version == AppInfo.VERSION && u.notes.isNotEmpty()) {
                var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                // A small pill under the title row, lined up with the text
                Surface(
                    // Material 3: a text button (no container), its label lined up with the text above
                    onClick = { open = !open }, shape = CircleShape,
                    color = if (app.maket.ui.theme.isExpressive) colors.surfaceContainerHigh else androidx.compose.ui.graphics.Color.Transparent,
                    modifier = Modifier.padding(start = if (app.maket.ui.theme.isExpressive) 54.dp else 42.dp, top = 8.dp),
                ) {
                    Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("What’s new in ${u.version}", "Что нового в ${u.version}"), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        val rot by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, label = "chev")
                        Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.padding(start = 2.dp).size(18.dp).graphicsLayer { rotationZ = rot }, tint = colors.primary)
                    }
                }
                AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column(Modifier.padding(start = 54.dp, top = 8.dp)) {
                        u.notes.forEach { line ->
                            Row(Modifier.padding(vertical = 3.dp)) {
                                Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(colors.primary))
                                Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp))
                            }
                        }
                    }
                }
            }
            if (available && u != null) {
                if (u.notes.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(tr("What’s new", "Что нового"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    u.notes.forEach { line ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(colors.primary))
                            Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                val p = Updates.progress
                if (p != null) {
                    app.maket.ui.components.ProgressBar(p, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(tr("Downloading… ${(p * 100).toInt()}%", "Загрузка… ${(p * 100).toInt()}%"), style = MaterialTheme.typography.labelLarge)
                } else {
                    if (app.maket.ui.theme.isExpressive) {
                        val uri = androidx.compose.ui.platform.LocalUriHandler.current
                        val mb = if (u.fileSize > 0) "${(u.fileSize / 1_048_576.0 * 10).toInt() / 10.0} MB" else null
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            app.maket.ui.components.HeroButton(updateLabel(u), if (u.fileUrl != null) Icons.Outlined.Download else Icons.Outlined.OpenInBrowser, Modifier.weight(1f), line = mb) { Haptics.play(Haptic.CONFIRM); scope.launch { Updates.install() } }
                            if (u.fileUrl != null) app.maket.ui.components.HeroTile(Icons.Outlined.OpenInBrowser, tr("On GitHub", "На GitHub")) { runCatching { uri.openUri(u.pageUrl) } }
                        }
                    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = {
                            Haptics.play(Haptic.CONFIRM)
                            scope.launch { Updates.install() }
                        }) {
                            Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            val mb = if (u.fileSize > 0) " · ${(u.fileSize / 1_048_576.0 * 10).toInt() / 10.0} MB" else ""
                            Text(updateLabel(u) + mb)
                        }
                        val uri = androidx.compose.ui.platform.LocalUriHandler.current
                        if (u.fileUrl != null) TextButton(onClick = { runCatching { uri.openUri(u.pageUrl) } }) { Text(tr("On GitHub", "На GitHub")) }
                    }
                }
            }
        }
    }
}

/** Where the app can't replace itself (iPhone, a copy unpacked by hand) the button says what it does: opens the page. */
private fun updateLabel(u: app.maket.data.UpdateInfo): String = if (u.fileUrl != null) tr("Update", "Обновить") else tr("Get it on GitHub", "Скачать на GitHub")

/** Home screen strip: "noderaft X is out" — opens Settings; can be closed for this version. */
@Composable
fun UpdateBanner(visible: Boolean, onOpen: () -> Unit, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AnimatedVisibility(visible, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Surface(
            onClick = { Haptics.play(Haptic.CLICK); onOpen() },
            shape = app.maket.ui.theme.rounded(24.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        ) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (app.maket.ui.theme.isExpressive) app.maket.ui.components.MarkShape(Icons.Outlined.NewReleases, app.maket.ui.components.UiShapes.Burst, app.maket.ui.components.Tone(colors.primary, colors.onPrimary), 48.dp)
                else Icon(Icons.Outlined.NewReleases, null)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(tr("${AppInfo.NAME} ${Updates.latest?.version ?: ""} is out", "Вышла ${AppInfo.NAME} ${Updates.latest?.version ?: ""}"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        Updates.latest?.notes?.firstOrNull() ?: tr("See what’s new", "Посмотрите, что нового"),
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
                app.maket.ui.components.Tip(tr("Hide", "Скрыть")) { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, tr("Hide", "Скрыть")) } }
            }
        }
    }
}
