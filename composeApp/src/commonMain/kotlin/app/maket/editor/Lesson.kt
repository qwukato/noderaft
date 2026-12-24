// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.maket.model.NodeType
import app.maket.platform.isDesktopPlatform
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.icons.MaketIcons
import app.maket.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.ln

/**
 * Learning by doing: five things everybody needs, right on the canvas. A step counts when it has really been done — in
 * any order — and nothing is done for the person: "Show me" only leads to the place.
 */
internal object Lesson {
    const val ALL = 31
    const val OVER = 33
    class Task(val icon: ImageVector, val title: String, val how: String, val show: ((EditorState) -> Unit)? = null)

    fun tasks(expanded: Boolean): List<Task> = listOf(
        Task(Icons.Outlined.OpenWith, tr("Move a layer", "Передвиньте слой"),
            if (isDesktopPlatform) tr("Press on it and drag", "Нажмите на него и тяните") else tr("Tap it, then drag it with your finger", "Нажмите на него и тяните пальцем")) { s ->
            s.tool = Tool.SELECT
            s.nodes.lastOrNull { it.visible && !it.locked && it.parentId != null && it.type != NodeType.GROUP && s.nodeMap[it.parentId]?.libKey == null }?.let { s.selection = setOf(it.id) }
            s.ensureSelectionVisible()
        },
        Task(Icons.Outlined.ZoomIn, tr("Move closer", "Приблизьте холст"),
            if (isDesktopPlatform) tr("Hold Ctrl and turn the wheel", "Удерживайте Ctrl и крутите колесо") else tr("Spread two fingers", "Разведите два пальца")),
        Task(MaketIcons.Fill, tr("Change a colour", "Смените цвет"),
            if (expanded) tr("Pick a layer: its colour is in Fill, on the right", "Выберите слой: его цвет справа, в «Заливке»") else tr("Pick a layer and tap the colour button below", "Выберите слой и нажмите кнопку цвета внизу")) { s ->
            if (s.selectedNodes.none { it.fills.isNotEmpty() }) s.nodes.lastOrNull { it.visible && !it.locked && it.type != NodeType.GROUP && it.fills.any { f -> f.visible } }?.let { s.selection = setOf(it.id) }
            s.openDock(Section.FILL)
        },
        Task(MaketIcons.Components, tr("Add a component", "Добавьте компонент"),
            tr("Open the library and tap any one", "Откройте библиотеку и нажмите на любой")) { s -> s.dockOpen = false; s.libraryTab = 0; s.libraryOpen = true },
        Task(Icons.Outlined.PlayArrow, tr("Play it", "Запустите"),
            tr("▶ at the top: the design works like a real app", "▶ наверху: дизайн работает как настоящее приложение")),
    )
}

@Composable
internal fun LessonCard(state: EditorState, done: Int, expanded: Boolean, onDone: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val bits by rememberUpdatedState(done)
    fun did(i: Int) { if (bits and (1 shl i) == 0) { Haptics.play(Haptic.CONFIRM); onDone(bits or (1 shl i)) } }

    // What the person does is seen by its result: a finished change in the file, another zoom, Play mode
    LaunchedEffect(state) {
        var was = state.document
        snapshotFlow { state.document }.collectLatest { now ->
            delay(260)
            if (now === was) return@collectLatest
            val step = stepBetween(was, now)
            was = now
            when (step.did) {
                Did.MOVE -> did(0)
                Did.FILL, Did.STROKE -> did(2)
                Did.ADD -> if (step.after?.libKey != null) did(3)
                else -> Unit
            }
        }
    }
    LaunchedEffect(state) {
        // (the view settling when a file opens isn't the person's doing)
        delay(900)
        var from = state.scale
        snapshotFlow { state.scale to state.viewTarget }.collectLatest { (s, flying) ->
            if (flying != null) return@collectLatest
            if (abs(ln(s / from)) > 0.14f) { delay(300); did(1); from = s }
        }
    }
    LaunchedEffect(state) { snapshotFlow { state.presenting }.collect { if (it) did(4) } }

    val tasks = Lesson.tasks(expanded)
    val at = tasks.indices.firstOrNull { done and (1 shl it) == 0 } ?: tasks.size
    Surface(shape = app.maket.ui.theme.floatingCardShape(), color = if (e) colors.secondaryContainer else app.maket.ui.theme.chromeColor(), contentColor = if (e) colors.onSecondaryContainer else colors.onSurface, shadowElevation = 3.dp, modifier = modifier.widthIn(max = 460.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            AnimatedContent(
                at,
                transitionSpec = {
                    (fadeIn(Motion.effects()) + slideInHorizontally(Motion.intOffsetSmooth) { it / 6 }) togetherWith (fadeOut(Motion.fastEffects()) + slideOutHorizontally(Motion.intOffsetSmooth) { -it / 6 })
                },
                label = "lesson",
            ) { i ->
                val t = tasks.getOrNull(i)
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val mark: @Composable () -> Unit = { Icon(t?.icon ?: Icons.Outlined.Check, null, Modifier.size(24.dp), tint = colors.onPrimary) }
                    if (e) app.maket.ui.components.ShapeAvatar(app.maket.ui.components.UiShapes.Cookie9, colors.primary, false) { mark() }
                    else Box(Modifier.size(44.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) { mark() }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t?.title ?: tr("That’s all you need", "Главное вы уже умеете"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (t == null) tr("The rest is in Find a command", "Остальное найдёте в «Найти команду»")
                            else if (state.nodes.isEmpty() && i != 1) tr("First add a frame: Phone, in the middle", "Сначала добавьте фрейм: «Телефон» в центре")
                            else t.how,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    tasks.indices.forEach { i ->
                        val w by animateDpAsState(if (i == at) 20.dp else 8.dp, Motion.fastSpatial(), label = "dot")
                        val c by animateColorAsState(if (done and (1 shl i) != 0 || i == at) colors.primary else colors.primary.copy(alpha = 0.25f), Motion.effects(), label = "dotc")
                        Box(Modifier.width(w).height(8.dp).clip(CircleShape).background(c))
                    }
                }
                val show = tasks.getOrNull(at)?.show
                if (at < tasks.size) TextButton(onClick = { Haptics.play(Haptic.TICK); onDone(Lesson.OVER) }) { Text(tr("Skip", "Пропустить")) }
                if (show != null && state.nodes.isNotEmpty()) TextButton(onClick = { Haptics.play(Haptic.TICK); show(state) }) { Text(tr("Show me", "Показать где")) }
                if (at >= tasks.size) TextButton(onClick = { Haptics.play(Haptic.CLICK); onDone(Lesson.OVER) }) { Text(tr("Got it", "Понятно")) }
            }
        }
    }
}
