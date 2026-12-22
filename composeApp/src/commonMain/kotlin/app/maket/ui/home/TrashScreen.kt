// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.home

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.data.Repository
import app.maket.data.TrashedMeta
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.ConfirmDialog
import app.maket.ui.tr
import kotlinx.coroutines.launch

/** Deleted files, kept 30 days: put one back, or remove it for good. */
@Composable
fun TrashScreen(onBack: () -> Unit, onChanged: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<TrashedMeta>?>(null) }
    var thumbs by remember { mutableStateOf<Map<String, app.maket.model.Document?>>(emptyMap()) }
    var emptying by remember { mutableStateOf(false) }
    suspend fun reload() {
        val l = Repository.listTrash()
        items = l
        thumbs = l.associate { it.id to Repository.loadTrashed(it.id) }
    }
    LaunchedEffect(Unit) { reload() }
    val e = app.maket.ui.theme.isExpressive
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (e) Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.surfaceContainerHighest).clickable { Haptics.play(Haptic.CLICK); onBack() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад"), Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(tr("Trash", "Корзина"), style = MaterialTheme.typography.headlineMedium)
                Text(tr("Files stay here for 30 days", "Файлы хранятся здесь 30 дней"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            if (!items.isNullOrEmpty()) app.maket.ui.components.HeroTile(Icons.Outlined.DeleteForever, tr("Empty the trash", "Очистить корзину"), size = 52.dp, tone = app.maket.ui.components.Tone(colors.errorContainer, colors.onErrorContainer)) { Haptics.play(Haptic.CLICK); emptying = true }
        }
        if (!e) Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад")) }
            Text(tr("Trash", "Корзина"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (!items.isNullOrEmpty()) TextButton(onClick = { emptying = true }) { Text(tr("Empty", "Очистить")) }
        }
        if (!e) Text(
            tr("Deleted files stay here for 30 days.", "Удалённые файлы хранятся здесь 30 дней."),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        val list = items
        if (list != null && list.isEmpty() && e) app.maket.ui.components.EmptyState(
            Icons.Outlined.DeleteOutline, tr("Trash is empty", "Корзина пуста"), tr("Deleted designs wait here, in case you change your mind.", "Удалённые макеты ждут здесь — вдруг передумаете."),
            Modifier.padding(top = 56.dp),
        )
        else if (list != null && list.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(56.dp), tint = colors.outline)
                Spacer(Modifier.height(12.dp))
                Text(tr("Trash is empty", "Корзина пуста"), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
            }
        }
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val l = list.orEmpty()
            itemsIndexed(l, key = { _, m -> m.id }) { i, m ->
                val big = 24.dp; val small = 6.dp
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) big else small, topEnd = if (i == 0) big else small,
                    bottomStart = if (i == l.lastIndex) big else small, bottomEnd = if (i == l.lastIndex) big else small,
                )
                Row(
                    Modifier.animateItem().fillMaxWidth().listSegment(i == 0, i == l.lastIndex, colors.surfaceBright).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        thumbs[m.id]?.let { Thumbnail(it, pad = 4.dp) }
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(m.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val days = (30 - ((app.maket.platform.nowMillis() - m.deletedAt) / 86_400_000L)).coerceAtLeast(0)
                        Text(tr("Deleted for good in $days days", "Удалится навсегда через $days " + when { days % 10 == 1L && days % 100 != 11L -> "день"; days % 10 in 2L..4L && days % 100 !in 12L..14L -> "дня"; else -> "дней" }), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (e) {
                        app.maket.ui.components.HeroTile(Icons.Outlined.RestoreFromTrash, tr("Restore", "Восстановить"), size = 48.dp, tone = app.maket.ui.components.toneOf(0)) { Haptics.play(Haptic.CONFIRM); scope.launch { Repository.restore(m.id); reload(); onChanged() } }
                        Spacer(Modifier.width(4.dp))
                        app.maket.ui.components.HeroTile(Icons.Outlined.DeleteForever, tr("Delete forever", "Удалить навсегда"), size = 48.dp, tone = app.maket.ui.components.Tone(colors.errorContainer, colors.onErrorContainer)) { Haptics.play(Haptic.CLICK); scope.launch { Repository.deleteForever(m.id); reload() } }
                        Spacer(Modifier.width(8.dp))
                    } else app.maket.ui.components.Tip(tr("Restore", "Восстановить")) {
                        IconButton(onClick = {
                            Haptics.play(Haptic.CONFIRM)
                            scope.launch { Repository.restore(m.id); reload(); onChanged() }
                        }) { Icon(Icons.Outlined.RestoreFromTrash, tr("Restore", "Восстановить"), tint = colors.primary) }
                    }
                    if (!e) app.maket.ui.components.Tip(tr("Delete forever", "Удалить навсегда")) {
                        IconButton(onClick = { scope.launch { Repository.deleteForever(m.id); reload() } }) {
                            Icon(Icons.Outlined.DeleteForever, tr("Delete forever", "Удалить навсегда"), tint = colors.error)
                        }
                    }
                }
            }
        }
    }
    if (emptying) {
        ConfirmDialog(
            tr("Empty the trash?", "Очистить корзину?"),
            tr("These files will be deleted for good.", "Эти файлы будут удалены навсегда."),
            tr("Empty", "Очистить"),
            onConfirm = { scope.launch { items.orEmpty().forEach { Repository.deleteForever(it.id) }; reload() } },
            onDismiss = { emptying = false },
        )
    }
}
