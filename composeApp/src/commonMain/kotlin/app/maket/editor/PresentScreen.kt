// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.maket.model.Node
import app.maket.platform.PlatformBackHandler
import kotlinx.coroutines.launch
import app.maket.ui.tr
import kotlin.math.min

/** Full screen preview of the page's top-level frames; swipe or use arrows to move between them. */
@Composable
fun PresentScreen(state: EditorState, onClose: () -> Unit) {
    val frames: List<Node> = remember(state.document, state.pageId) {
        state.topFrames().sortedWith(compareBy({ it.y }, { it.x }))
    }
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val pager = rememberPagerState { frames.size.coerceAtLeast(1) }
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(true) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            fr.requestFocus()
        } catch (_: Exception) {
        }
    }
    PlatformBackHandler(true) { onClose() }
    val tree = remember(state.document, state.pageId) { buildTree(state.nodes) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0F0D13))
            .focusRequester(fr)
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.Escape -> { onClose(); true }
                    Key.DirectionRight, Key.Spacebar, Key.PageDown -> { scope.launch { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(frames.size - 1)) }; true }
                    Key.DirectionLeft, Key.PageUp -> { scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) }; true }
                    else -> false
                }
            }
    ) {
        if (frames.isEmpty()) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("No frames to present", "Нет фреймов для показа"), style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    tr("Presentation shows the top-level frames of the current page.", "Презентация показывает фреймы верхнего уровня текущей страницы."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
                val f = frames[index]
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .pointerInput(Unit) { detectTapGestures { chrome = !chrome } }
                ) {
                    val pad = 16.dp.toPx()
                    val s = min((size.width - pad * 2) / f.w, (size.height - pad * 2) / f.h)
                    val ox = (size.width - f.w * s) / 2f
                    val oy = (size.height - f.h * s) / 2f
                    val env = RenderEnv(measurer, state.document.images, state.imageCache, pixelScale = s, pages = state.document.pages)
                    withTransform({
                        translate(ox, oy)
                        scale(s, s, Offset.Zero)
                        translate(-f.x, -f.y)
                    }) {
                        drawNode(f.copy(rotation = 0f), tree, env)
                    }
                }
            }
        }
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(onClick = onClose) { Icon(Icons.Outlined.Close, tr("Close presentation", "Закрыть презентацию")) }
                if (frames.isNotEmpty()) {
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text(
                            "${frames[pager.currentPage.coerceIn(0, frames.size - 1)].name} · ${pager.currentPage + 1} " + tr("of", "из") + " ${frames.size}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
        if (frames.size > 1) {
            AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
                Row(Modifier.safeDrawingPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FilledTonalIconButton(onClick = { scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) } }, enabled = pager.currentPage > 0) {
                        Icon(Icons.Outlined.ChevronLeft, tr("Previous", "Предыдущий"))
                    }
                    FilledTonalIconButton(onClick = { scope.launch { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(frames.size - 1)) } }, enabled = pager.currentPage < frames.size - 1) {
                        Icon(Icons.Outlined.ChevronRight, tr("Next", "Следующий"))
                    }
                }
            }
        }
    }
}
