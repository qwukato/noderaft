// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.pressScale
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue

class FabMenuEntry(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * M3 Expressive FAB menu: up to six 56 dp full-round items in primary container (24 dp padding, 24 dp icon, 8 dp to a
 * title-medium label), 4 dp apart, end-aligned 8 dp above the FAB, which turns into the round close button.
 *
 * Motion: the items rise out of the FAB one after another, nearest first (35 ms apart) — each fades in on the
 * fast-effects spring while it grows from 70 % and slides up 16 dp on the default spatial spring, from its corner by
 * the FAB. Closing folds them all back towards the FAB at once, quicker, without bounce.
 * Tap outside or Back closes it. Place it in the FAB's box: it positions itself from the FAB's bounds.
 */
@Composable
fun FabMenu(open: Boolean, entries: List<FabMenuEntry>, onDismiss: () -> Unit) {
    val n = entries.size
    val shown = remember(n) { List(n) { Animatable(0f) } }
    var mounted by androidx.compose.runtime.mutableStateOf(false)
    LaunchedEffect(open, n) {
        if (open) {
            mounted = true
            kotlinx.coroutines.coroutineScope {
                for (k in 0 until n) {
                    val item = shown[n - 1 - k] // nearest the FAB first
                    launch { item.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 380f)) }
                    kotlinx.coroutines.delay(35)
                }
            }
        } else if (mounted) {
            kotlinx.coroutines.coroutineScope {
                shown.forEach { a -> launch { a.animateTo(0f, spring(dampingRatio = 1f, stiffness = 1600f)) } }
            }
            mounted = false
        }
    }
    if (!mounted) return
    val density = androidx.compose.ui.platform.LocalDensity.current
    // The popup gets 12 dp of room on every side so the items' shadows aren't cut off at its edge
    val pad = 12.dp
    val padPx = with(density) { pad.roundToPx() }
    val gap = with(density) { 8.dp.roundToPx() }
    val rise = with(density) { 16.dp.toPx() }
    val place = remember(gap, padPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(anchorBounds.right - popupContentSize.width + padPx, anchorBounds.top - gap - popupContentSize.height + padPx)
        }
    }
    val colors = MaterialTheme.colorScheme
    Popup(place, onDismissRequest = onDismiss, properties = PopupProperties(focusable = open)) {
        val pull = rememberPopupPull(open, onDismiss)
        Column(Modifier.backCard(pull) { androidx.compose.ui.graphics.TransformOrigin(1f, 1f) }.padding(pad), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            entries.forEachIndexed { i, entry ->
                val a = shown[i]
                val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Surface(
                    onClick = { Haptics.play(Haptic.CLICK); entry.onClick() },
                    enabled = open,
                    shape = CircleShape,
                    color = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                    shadowElevation = 6.dp,
                    interactionSource = interaction,
                    modifier = Modifier
                        .graphicsLayer {
                            val v = a.value
                            alpha = (v * 1.6f).coerceIn(0f, 1f)
                            val sc = 0.7f + 0.3f * v
                            scaleX = sc; scaleY = sc
                            translationY = (1f - v) * rise
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)
                        }
                        .pressScale(interaction, 0.94f),
                ) {
                    Row(Modifier.height(56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(entry.icon, null, Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(entry.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
