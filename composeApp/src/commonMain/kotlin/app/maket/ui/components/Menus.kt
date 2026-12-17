package app.maket.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.max

/*
 * Menus and dialogs that open and close with motion. Material's own dropdown leaves in 75 ms and its
 * dialogs vanish at once; these grow from where they came from and fade away just as gently.
 */

private class MenuPosition(
    val offset: DpOffset,
    val density: Density,
    val onOrigin: (TransformOrigin) -> Unit,
) : PopupPositionProvider {
    /** Side chosen when the menu opened: kept while it's open, so a menu that changes height grows in place. */
    var below: Boolean? = null
    var startAligned: Boolean? = null
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val margin = with(density) { 8.dp.roundToPx() }
        val dx = with(density) { offset.x.roundToPx() }
        val dy = with(density) { offset.y.roundToPx() }
        val w = popupContentSize.width
        val h = popupContentSize.height
        // Start-aligned under the anchor; flip to its end or above it when there is no room
        val start = startAligned ?: (anchorBounds.left + dx + w <= windowSize.width - margin).also { startAligned = it }
        var x = if (start) anchorBounds.left + dx else anchorBounds.right - w - dx
        x = x.coerceIn(margin, max(margin, windowSize.width - w - margin))
        val belowY = anchorBounds.bottom + dy
        val aboveY = anchorBounds.top - h - dy
        val down = below ?: (belowY + h <= windowSize.height - margin || aboveY < margin).also { below = it }
        var y = if (down) belowY else aboveY
        y = y.coerceIn(margin, max(margin, windowSize.height - h - margin))
        val px = (((anchorBounds.left + anchorBounds.right) / 2f - x) / w.coerceAtLeast(1)).coerceIn(0f, 1f)
        val py = if (y >= anchorBounds.top) 0f else 1f
        onOrigin(TransformOrigin(px, py))
        return IntOffset(x, y)
    }
}

/**
 * Drop-in for Material's DropdownMenu: grows from its anchor with a soft spring and shrinks back on close.
 * Same parameters, so call sites only change the import.
 */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    shape: Shape = MaterialTheme.shapes.large,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    // One progress value drives the motion, read only in the draw layer: no recomposition per frame, no jump when
    // the position (and so the growth origin) is worked out after the first layout — that is what made it jerky
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            shown = true
            // M3 menu: expands from its anchor edge with an emphasized-decelerate feel, quick to settle
            progress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 520f))
        } else if (shown) {
            progress.animateTo(0f, tween(140, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            shown = false
        }
    }
    if (!expanded && !shown) return
    val density = LocalDensity.current
    val origin = remember { arrayOf(TransformOrigin(0.5f, 0f)) }
    val provider = remember(offset, density) { MenuPosition(offset, density) { origin[0] = it } }
    // A new opening picks its side again (kept while open, so a menu that changes height grows in place)
    val was = remember { booleanArrayOf(false) }
    if (expanded && !was[0]) { provider.below = null; provider.startAligned = null }
    was[0] = expanded
    Popup(popupPositionProvider = provider, onDismissRequest = onDismissRequest, properties = PopupProperties(focusable = true)) {
        Surface(
            shape = shape, color = containerColor, shadowElevation = 3.dp, tonalElevation = 2.dp,
            modifier = Modifier.padding(4.dp).graphicsLayer {
                val p = progress.value
                val o = origin[0]
                // Grows down (or up) from the anchor side: mostly height, a touch of width, fading in fast
                transformOrigin = TransformOrigin(o.pivotFractionX, o.pivotFractionY)
                scaleY = 0.72f + 0.28f * p
                scaleX = 0.94f + 0.06f * p
                alpha = (p * 2.2f).coerceIn(0f, 1f)
            },
        ) {
            Column(
                modifier.width(IntrinsicSize.Max).widthIn(min = 112.dp).padding(vertical = 8.dp).verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

/**
 * A dialog drawn over the app (through the sheet host) that scales in and fades out — even when its caller
 * simply stops showing it.
 */
@Composable
fun AnimatedDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    val host = LocalSheetHost.current
    if (host == null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest) { content() }
        return
    }
    val vis = remember { MutableTransitionState(false).apply { targetState = true } }
    val entry = remember { SheetEntry() }
    val body: @Composable () -> Unit = {
        app.maket.platform.PlatformBackHandler(vis.targetState) { onDismissRequest() }
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(vis, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismissRequest() },
                )
            }
            AnimatedVisibility(
                vis, Modifier.align(Alignment.Center).imePadding().padding(24.dp),
                enter = fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.85f, stiffness = 520f), initialScale = 0.9f),
                exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.94f),
            ) { content() }
        }
        if (!vis.targetState && !vis.currentState && vis.isIdle) LaunchedEffect(Unit) { host.entries -= entry }
    }
    SideEffect { entry.content = body }
    DisposableEffect(host) {
        host.entries += entry
        onDispose { vis.targetState = false }
    }
}

/** The M3 basic dialog card: optional icon, centred title, body, buttons at the end. */
@Composable
fun DialogCard(
    title: String,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.secondary,
    buttons: @Composable () -> Unit,
    body: @Composable () -> Unit,
) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp, modifier = Modifier.widthIn(min = 280.dp, max = 560.dp)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) {
                androidx.compose.material3.Icon(icon, null, tint = iconTint)
                Spacer(Modifier.height(16.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth()) { body() }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { buttons() }
        }
    }
}

/** Draws [content] above the app and every open sheet (it doesn't take touches unless its content does). */
@Composable
fun HostOverlay(content: @Composable () -> Unit) {
    val host = LocalSheetHost.current
    if (host == null) { content(); return }
    val entry = remember { SheetEntry() }
    SideEffect { entry.content = content }
    DisposableEffect(host) {
        host.top += entry
        onDispose { host.top -= entry }
    }
}
