package app.maket.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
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
import app.maket.ui.Motion

class FabMenuEntry(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * M3 Expressive FAB menu, shown over the FAB it belongs to: up to six 56 dp pill items in primary container, end
 * aligned 8 dp above the FAB, 4 dp apart. They come out of the FAB nearest-first (scale from their end edge on the
 * fast spatial spring) and fold back the same way; a tap outside or Back closes the menu. Put it inside the FAB's
 * box: it places itself from the FAB's bounds.
 */
@Composable
fun FabMenu(open: Boolean, entries: List<FabMenuEntry>, onDismiss: () -> Unit) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !shown.targetState && shown.isIdle) return
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    val place = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(anchorBounds.right - popupContentSize.width, anchorBounds.top - gap - popupContentSize.height)
        }
    }
    val colors = MaterialTheme.colorScheme
    Popup(place, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            entries.forEachIndexed { i, entry ->
                val order = entries.lastIndex - i // nearest the FAB first
                AnimatedVisibility(
                    shown,
                    enter = fadeIn(tween(100, delayMillis = order * 25)) +
                        scaleIn(spring(dampingRatio = 0.6f, stiffness = 800f), initialScale = 0.5f, transformOrigin = TransformOrigin(1f, 1f)) +
                        expandVertically(spring(dampingRatio = 0.9f, stiffness = 700f), expandFrom = Alignment.Bottom),
                    exit = fadeOut(tween(90)) +
                        scaleOut(spring(dampingRatio = 1f, stiffness = 1600f), targetScale = 0.6f, transformOrigin = TransformOrigin(1f, 1f)) +
                        shrinkVertically(spring(dampingRatio = 1f, stiffness = 1600f), shrinkTowards = Alignment.Bottom),
                ) {
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    // Pressed, the pill squares its corners a little (shape morph) instead of shrinking
                    val r by androidx.compose.animation.core.animateDpAsState(if (pressed) 16.dp else 28.dp, Motion.fastSpatial(), label = "fmr")
                    Surface(
                        onClick = { Haptics.play(Haptic.CLICK); entry.onClick() },
                        shape = RoundedCornerShape(r),
                        color = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                        shadowElevation = 3.dp,
                        interactionSource = interaction,
                    ) {
                        Row(Modifier.height(56.dp).padding(start = 20.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(entry.icon, null, Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(entry.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
