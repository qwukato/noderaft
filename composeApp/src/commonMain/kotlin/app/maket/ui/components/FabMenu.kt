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
import kotlin.math.roundToInt

class FabMenuEntry(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * M3 Expressive FAB menu, built to the Material tokens (FabMenuBaselineTokens):
 * items 56 dp tall, full-round, primary container, level-3 shadow, 24 dp start/end padding, 24 dp icon 8 dp from a
 * title-medium label; 4 dp between items; 8 dp above the close button; end-aligned with the FAB.
 * Motion as in Material's FloatingActionButtonMenu: items are revealed one by one from the bottom (a stagger on the
 * slow-effects spring); each one's width grows out from its end edge on the fast-spatial spring while it fades in on
 * the fast-effects spring; closing runs the same in reverse. Tap outside or Back closes it.
 * Place it in the FAB's box: it positions itself from the FAB's bounds.
 */
@Composable
fun FabMenu(open: Boolean, entries: List<FabMenuEntry>, onDismiss: () -> Unit) {
    val n = entries.size
    // How many items (from the bottom) are revealed — animated as a number so they come one after another
    val revealed = remember { Animatable(0f) }
    LaunchedEffect(open, n) {
        revealed.animateTo(if (open) n.toFloat() else 0f, spring(dampingRatio = 1f, stiffness = 800f, visibilityThreshold = 0.01f))
    }
    if (!open && revealed.value <= 0.001f && !revealed.isRunning) return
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
                val fromBottom = n - 1 - i
                val on = revealed.value > fromBottom + 0.01f
                val width by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 800f), label = "fmw")
                val alpha by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 1f, stiffness = 3800f), label = "fma")
                Surface(
                    onClick = { Haptics.play(Haptic.CLICK); entry.onClick() },
                    shape = CircleShape,
                    color = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f) }
                        // Width grows from the end edge (the FAB's side); the content is clipped, never squeezed
                        .layout { m, c ->
                            val p = m.measure(c)
                            val w = (p.width * width.coerceAtLeast(0f)).roundToInt()
                            layout(w, p.height) { p.place(w - p.width, 0) }
                        }
                        .clipToBounds(),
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
