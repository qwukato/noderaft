// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.maket.AppInfo
import app.maket.data.TimeSpent
import app.maket.ui.components.AnimatedDialog
import app.maket.ui.components.DialogCard
import app.maket.ui.theme.isExpressive
import app.maket.ui.tr
import kotlinx.coroutines.delay

/** All the time in the app: what was counted, what there was before it, and where that is known from. The person can put it right. */
@Composable
internal fun TimeDialog(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var asked by remember { mutableStateOf(false) }
    fun show(ms: Long) = (ms / 360_000).let { if (it % 10 == 0L) "${it / 10}" else tr("${it / 10}.${it % 10}", "${it / 10},${it % 10}") }
    var before by remember(TimeSpent.before) { mutableStateOf(show(TimeSpent.before)) }
    val said = before.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..100_000.0 }
    // Back from Android's settings: its count is taken as soon as it may be
    LaunchedEffect(asked) { if (asked) while (!TimeSpent.fromSystem) { delay(700); TimeSpent.lookBack() } }
    fun done() { if (said != null && before != show(TimeSpent.before)) TimeSpent.say((said * 3_600_000).toLong()); onDismiss() }
    AnimatedDialog(onDismissRequest = onDismiss) {
        DialogCard(
            tr("Time in ${AppInfo.NAME}", "Время в ${AppInfo.NAME}"), icon = Icons.Outlined.Schedule,
            buttons = {
                TextButton(onClick = onDismiss) { Text(tr("Cancel", "Отмена")) }
                if (isExpressive) Button(onClick = ::done, enabled = said != null) { Text(tr("Done", "Готово")) } else TextButton(onClick = ::done, enabled = said != null) { Text(tr("Done", "Готово")) }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text((if (TimeSpent.guessed) "≈ " else "") + TimeSpent.hours(TimeSpent.total), style = MaterialTheme.typography.displaySmall, color = colors.primary, textAlign = TextAlign.Center)
                @Composable fun line(what: String, much: String) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(what, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f).padding(end = 12.dp))
                    Text(much, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                }
                line(tr("Counted by the app", "Посчитало приложение"), TimeSpent.words(TimeSpent.counted))
                line(
                    when {
                        TimeSpent.fromSystem -> tr("Before that, as the system counted", "До этого, по данным системы")
                        TimeSpent.guessed -> tr("Before that, by the history of your designs", "До этого, по истории ваших проектов")
                        else -> tr("Before that", "До этого")
                    }, (if (TimeSpent.guessed) "≈ " else "") + TimeSpent.words(TimeSpent.before),
                )
                TextField(
                    value = before, onValueChange = { v -> before = v.filter { it.isDigit() || it == '.' || it == ',' }.take(8) }, singleLine = true,
                    label = { Text(tr("Before that, hours", "До этого, часов")) },
                    supportingText = { Text(tr("Put it right if you know better", "Поправьте, если помните точнее")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (said != null) done() }),
                    shape = if (isExpressive) RoundedCornerShape(16.dp) else TextFieldDefaults.shape,
                    colors = if (isExpressive) TextFieldDefaults.colors(focusedContainerColor = colors.surfaceContainerHighest, unfocusedContainerColor = colors.surfaceContainerHighest, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent) else TextFieldDefaults.colors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (app.maket.platform.countsTime && !TimeSpent.fromSystem) {
                    FilledTonalButton(onClick = { TimeSpent.say(null); app.maket.platform.askSystemTime(); asked = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("Take the exact time from Android", "Взять точное время у Android"), textAlign = TextAlign.Center) }
                    Text(
                        tr("Android has counted it since the first install. Allow ${AppInfo.NAME} the “Usage access” in the list that opens, then come back.", "Android считает его с первой установки. Включите ${AppInfo.NAME} «Доступ к истории использования» в открывшемся списке и вернитесь."),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
