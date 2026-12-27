// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.maket.figma.FigmaWeb
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.tr
import kotlinx.coroutines.launch

/** Designs from Figma: a `.fig` file, a link, or layers from the clipboard. */
@Composable
fun FigmaSheet(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    // (a link copied just now is there already)
    var link by remember { mutableStateOf(runCatching { clip.getText()?.text }.getOrNull()?.trim()?.takeIf { it.length < 600 && FigmaWeb.link(it) != null }.orEmpty()) }
    var key by remember { mutableStateOf(FigmaWeb.key) }
    var keyOpen by remember { mutableStateOf(FigmaWeb.key.isEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    val at = FigmaWeb.link(link)

    @Composable fun way(icon: ImageVector, title: String, about: String, go: () -> Unit) = Row(
        Modifier.fillMaxWidth().clip(app.maket.ui.theme.rounded(20.dp)).background(colors.surfaceBright).clickable { Haptics.play(Haptic.CLICK); go() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.primary)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(about, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }

    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        Text(tr("From Figma", "Из Figma"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp))
        Text(
            tr("Pages, layers, auto layout, components, colours with their modes, styles and the prototype stay what they were.", "Страницы, слои, автолэйаут, компоненты, цвета с режимами, стили и прототип останутся какими были."),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 16.dp),
        )
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            way(Icons.Outlined.FileOpen, tr("Open a .fig file", "Открыть файл .fig"), tr("In Figma: File → Save local copy. Works without internet", "В Figma: File → Save local copy. Работает без интернета")) {
                scope.launch {
                    val f = app.maket.platform.pickAnyFile(listOf("*/*")) ?: return@launch
                    if (app.maket.figma.FigmaFile.isIt(f.second)) { IncomingFiles.offer(f.second); onDismiss() } else message = tr("“${f.first}” isn’t a Figma file", "«${f.first}» — не файл Figma")
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = colors.error, modifier = Modifier.padding(horizontal = 8.dp)) }

            Text(tr("Or by link", "Или по ссылке"), style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
            Column(Modifier.fillMaxWidth().clip(app.maket.ui.theme.rounded(20.dp)).background(colors.surfaceBright).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = link, onValueChange = { link = it.trim() }, singleLine = true, shape = app.maket.ui.theme.rounded(16.dp, 4.dp), modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr("Link to the design", "Ссылка на дизайн")) }, leadingIcon = { Icon(Icons.Outlined.Link, null) }, isError = link.isNotEmpty() && at == null,
                    supportingText = {
                        Text(when {
                            at == null && link.isNotEmpty() -> tr("This isn’t a link to a Figma design", "Это не ссылка на дизайн в Figma")
                            at != null && at.name.isNotEmpty() -> at.name
                            else -> tr("Share → Copy link", "Share → Copy link")
                        }, maxLines = 1)
                    },
                )
                AnimatedVisibility(keyOpen, enter = androidx.compose.animation.expandVertically(Motion.intSizeSmooth) + androidx.compose.animation.fadeIn(Motion.effects()), exit = androidx.compose.animation.shrinkVertically(Motion.intSizeSmooth) + androidx.compose.animation.fadeOut(Motion.effects())) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = key, onValueChange = { key = it.trim(); FigmaWeb.key = key }, singleLine = true, shape = app.maket.ui.theme.rounded(16.dp, 4.dp), modifier = Modifier.fillMaxWidth(),
                            label = { Text(tr("Your Figma key", "Ваш ключ Figma")) }, leadingIcon = { Icon(Icons.Outlined.Lock, null) }, visualTransformation = PasswordVisualTransformation(),
                            trailingIcon = { IconButton(onClick = { clip.getText()?.text?.trim()?.takeIf { it.startsWith("figd_") || it.length in 20..200 && ' ' !in it }?.let { key = it; FigmaWeb.key = it } }) { Icon(Icons.Outlined.ContentPaste, tr("Paste", "Вставить")) } },
                        )
                        Text(
                            tr("Figma gives designs by link only with a key of yours: Settings → Security → Personal access tokens, with the right to read file content. It’s kept on this device and is sent only to Figma.",
                                "По ссылке Figma отдаёт дизайн только с вашим ключом: Settings → Security → Personal access tokens, право «File content: read». Ключ хранится на этом устройстве и отправляется только в Figma."),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                        TextButton(onClick = { runCatching { links.openUri("https://www.figma.com/settings") } }) { Text(tr("Open Figma’s settings", "Открыть настройки Figma")) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    fun open(only: Boolean) {
                        val l = at ?: return
                        Haptics.play(Haptic.CLICK)
                        IncomingFiles.figma += { say -> FigmaWeb.fetch(l, only, say) }
                        onDismiss()
                    }
                    Button(onClick = { open(false) }, enabled = at != null && key.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(tr("Whole design", "Весь дизайн"), maxLines = 1) }
                    if (at?.node != null) androidx.compose.material3.FilledTonalButton(onClick = { open(true) }, enabled = key.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(tr("Only this layer", "Только слой"), maxLines = 1) }
                }
                if (!keyOpen) TextButton(onClick = { keyOpen = true }) { Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text(tr("Change the key", "Сменить ключ")) }
            }
            Text(tr("There and back", "Туда и обратно"), style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
            Text(
                if (app.maket.platform.isDesktopPlatform) tr("Layers copied in Figma paste into any design here with Ctrl+V, and layers copied here paste into Figma. A whole design goes there as a .fig file: ⋮ of the design → For Figma.",
                    "Слои, скопированные в Figma, вставляются в любой дизайн здесь через Ctrl+V, а скопированные здесь — в Figma. Весь дизайн уходит туда файлом .fig: ⋮ у дизайна → «Для Figma».")
                else tr("Layers copied in Figma paste into a design here. Back: Export → Figma in the editor, or ⋮ of a design → For Figma saves it as a .fig file.",
                    "Слои, скопированные в Figma, вставляются в дизайн здесь. Обратно: «Экспорт» → Figma в редакторе, или ⋮ у дизайна → «Для Figma» — сохранит файл .fig."),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** Sends a saved design as a `.fig` file for Figma. */
internal fun sendFig(id: String) {
    kotlinx.coroutines.MainScope().launch {
        IncomingFiles.busy = true; IncomingFiles.saying = tr("Making a file for Figma…", "Готовим файл для Figma…")
        val doc = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { app.maket.data.Repository.load(id) }.getOrNull() }
        if (doc == null) { IncomingFiles.busy = false; IncomingFiles.saying = null; return@launch }
        sendFig(doc)
    }
}

/**
 * Makes a `.fig` file of a design ([only]: of these layers of page [on]) and gives it away: the share sheet on a phone, the Downloads
 * folder on a computer. The screen says how it goes and the work can be given up.
 */
internal fun sendFig(doc: app.maket.model.Document, on: String? = null, only: Set<String> = emptySet(), name: String = doc.name) {
    kotlinx.coroutines.MainScope().launch {
        IncomingFiles.busy = true; IncomingFiles.saying = tr("Making a file for Figma…", "Готовим файл для Figma…")
        val job = launch {
            try {
                val where = figFile(doc, on, only, name)
                if (where == null) IncomingFiles.unmade = true else if (where.isNotEmpty()) IncomingFiles.made = where
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { IncomingFiles.unmade = true }
        }
        IncomingFiles.stop = { job.cancel() }
        job.join()
        IncomingFiles.busy = false; IncomingFiles.saying = null; IncomingFiles.stop = null
    }
}

/** Writes the file and hands it over: where it is, "" when it was shared, null when it didn't work. */
private suspend fun figFile(doc: app.maket.model.Document, on: String?, only: Set<String>, name: String): String? {
    val path = app.maket.platform.handOverPath(app.maket.figma.FigmaBridge.fileName(name))
    var whole = false
    try {
        val out = kotlinx.coroutines.withContext(app.maket.platform.ioDispatcher) { app.maket.platform.fileSink(path) }
        try { app.maket.figma.FigmaBridge.fig(doc, out, on, only) } finally { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + app.maket.platform.ioDispatcher) { out.close() } }
        whole = true
    } finally { if (!whole) runCatching { app.maket.platform.deleteFile(path) } }
    return app.maket.platform.handOver(path, "application/octet-stream")
}
