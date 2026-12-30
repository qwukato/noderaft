// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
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
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import app.maket.ui.components.verticalScroll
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
import androidx.compose.ui.graphics.luminance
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
    /** Room from the menu's top to the bottom of the window, once it is placed: a page that grows scrolls past it. */
    val onRoom: (Int) -> Unit = {},
    /** Opened by a click at a point (a context menu): it moves up as far as it must to show whole, like in Figma. */
    val atPoint: Boolean = false,
) : PopupPositionProvider {
    /** Side chosen when the menu opened: kept while it's open, so a menu that changes height grows in place. */
    var below: Boolean? = null
    var startAligned: Boolean? = null
    /** Where the menu's top-left landed when it opened. A page inside it that changes height ("More") keeps
     *  the menu where it is — it grows from that edge instead of the whole menu jumping to a new spot. */
    var placed: IntOffset? = null
    fun reset() { below = null; startAligned = null; placed = null }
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
        if (atPoint) {
            val y = (placed?.y ?: (anchorBounds.top + dy)).coerceIn(margin, max(margin, windowSize.height - h - margin))
            val at = IntOffset(placed?.x?.coerceIn(margin, max(margin, windowSize.width - w - margin)) ?: x, y)
            if (placed == null && w > 0 && h > 0) {
                placed = at
                onRoom(windowSize.height - margin * 2)
                onOrigin(TransformOrigin(((anchorBounds.left - at.x) / w.toFloat()).coerceIn(0f, 1f), ((anchorBounds.top - at.y) / h.toFloat()).coerceIn(0f, 1f)))
            }
            return at
        }
        val belowY = anchorBounds.bottom + dy
        val aboveY = anchorBounds.top - h - dy
        val roomBelow = windowSize.height - margin - belowY
        val roomAbove = anchorBounds.top - dy - margin
        // Below when it fits; otherwise the side with more room. A menu taller than its side stays on that side
        // and scrolls (it is never pushed over its anchor, which made a long menu grow out of the far corner)
        val down = below ?: (h <= roomBelow || roomBelow >= roomAbove).also { below = it }
        var y = if (down) belowY else max(margin, aboveY)
        y = y.coerceIn(margin, max(margin, windowSize.height - margin - minOf(h, if (down) roomBelow else roomAbove)))
        val p0 = placed
        if (p0 != null) {
            // Already open: stay put, only nudged as far as needed to keep a grown menu on screen
            x = p0.x.coerceIn(margin, max(margin, windowSize.width - w - margin))
            // Top edge pinned (rows above don't move, new ones appear below); shifted up only if it would leave the screen
            y = p0.y.coerceIn(margin, max(margin, windowSize.height - h - margin))
            return IntOffset(x, y)
        }
        if (w > 0 && h > 0) { placed = IntOffset(x, y); onRoom(if (down) windowSize.height - margin - y else roomAbove) }
        // Grows out of the anchor: from its top edge when below it, from its bottom edge when above
        val px = (((anchorBounds.left + anchorBounds.right) / 2f - x) / w.coerceAtLeast(1)).coerceIn(0f, 1f)
        val py = if (down) 0f else 1f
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
    containerColor: Color = menuColor(),
    /** Expressive only: the menu has no container of its own, its [MenuGroup]s are cards 2 dp apart. */
    segmented: Boolean = false,
    /** A context menu: opens at the very point of the click and shifts so that all of it shows. */
    atPoint: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Grows from the anchor and fades in (scale + fade, as before), but driven by one value read only in the draw
    // layer: nothing recomposes per frame and the growth point never jumps once the menu has been placed
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val closing = remember { booleanArrayOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            closing[0] = false
            shown = true
            // Material 3: a gentle, critically damped grow. Expressive: the same grow with a small springy overshoot
            progress.animateTo(1f, if (app.maket.ui.Motion.expressive) spring(dampingRatio = 0.8f, stiffness = 380f) else spring(dampingRatio = 1f, stiffness = 500f))
        } else if (shown) {
            closing[0] = true
            progress.animateTo(0f, tween(160, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            shown = false
        }
    }
    if (!expanded && !shown) return
    val density = LocalDensity.current
    val origin = remember { arrayOf(TransformOrigin(0.5f, 0f)) }
    var room by remember { mutableStateOf(Int.MAX_VALUE) }
    val provider = remember(offset, density) { MenuPosition(offset, density, { origin[0] = it }, { if (it != room) room = it }, atPoint) }
    // A new opening finds its place again; while open the place is kept
    val was = remember { booleanArrayOf(false) }
    if (expanded && !was[0]) { provider.reset(); room = Int.MAX_VALUE }
    was[0] = expanded
    // (on its way out it lets go of the touches: what is under it answers at once)
    Popup(popupPositionProvider = provider, onDismissRequest = onDismissRequest, properties = PopupProperties(focusable = expanded)) {
      val pull = rememberPopupPull(expanded, onDismissRequest)
      androidx.compose.runtime.CompositionLocalProvider(LocalInMenu provides true) {
        // Material 3: the menu container is extra-small (4 dp corners) on surface container, level-2 shadow;
        // Expressive keeps the fuller, rounder menu the caller asked for
        val e = app.maket.ui.theme.isExpressive
        val split = e && segmented
        Surface(
            shape = if (split) RoundedCornerShape(20.dp) else if (e) shape else MaterialTheme.shapes.extraSmall,
            // Cards lie on one plate a tone deeper, so the seams between them are clean lines with no shadows inside
            color = if (split) segmentGap() else if (e) containerColor else menuColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 3.dp,
            modifier = Modifier.padding(4.dp).graphicsLayer {
                val p = progress.value
                transformOrigin = origin[0]
                if (closing[0]) {
                    // Leaving: a small shrink while it fades, quicker than the arrival
                    val s = (0.92f + 0.08f * p) * (1f - 0.1f * pull.progress)
                    scaleX = s; scaleY = s
                    alpha = p
                } else {
                    val s = (0.85f + 0.15f * p) * (1f - 0.1f * pull.progress)
                    scaleX = s; scaleY = s
                    alpha = (p * 1.8f).coerceIn(0f, 1f)
                }
            },
        ) {
            Column(
                modifier.width(IntrinsicSize.Max).widthIn(min = 112.dp)
                    .then(if (room == Int.MAX_VALUE) Modifier else Modifier.heightIn(max = with(density) { (room - 8.dp.roundToPx()).coerceAtLeast(0).toDp() }))
                    .verticalScroll(rememberScrollState())
                    // The items carry their own height: a thin even edge is enough (it was a wide empty strip)
                    .padding(vertical = if (split) 0.dp else MenuEdge),
                content = content,
            )
        }
      }
    }
}

/**
 * The ground of a menu: surface container, as Material has it. The dark canvas is of that very tone, so in dark a menu is a step
 * lighter — it stands out by its tone, not by a shadow nobody sees there.
 */
@Composable @androidx.compose.runtime.ReadOnlyComposable
internal fun menuColor(): Color = MaterialTheme.colorScheme.let { if (it.surface.luminance() < 0.5f) it.surfaceContainerHigh else it.surfaceContainer }

/** What shows between the cards of a segmented menu. */
@Composable @androidx.compose.runtime.ReadOnlyComposable
private fun segmentGap(): Color = MaterialTheme.colorScheme.let { if (it.surface.luminance() < 0.5f) it.surfaceContainerLowest else it.surfaceContainerHighest }

/** A line between kinds of actions in a plain menu: from edge to edge in Material 3, short and inset in Expressive. */
@Composable
internal fun MenuLine() = androidx.compose.material3.HorizontalDivider(
    if (app.maket.ui.theme.isExpressive) Modifier.padding(horizontal = 16.dp, vertical = 4.dp) else Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant,
)

/** The free strip above the first and below the last item of every menu. */
internal val MenuEdge = 4.dp

/** Expressive menu items are rounded and sit 4 dp in from the menu's edge; Material 3's run edge to edge. */
@Composable
internal fun Modifier.menuItemInset(): Modifier =
    if (app.maket.ui.theme.isExpressive) padding(horizontal = 4.dp).clip(RoundedCornerShape(12.dp)) else this

/** Height of one menu item: 44 dp in Expressive menus, 48 dp in Material 3. */
@Composable
internal fun menuItemHeight() = if (app.maket.ui.theme.isExpressive) 44.dp else 48.dp

/**
 * One card of a segmented (Expressive) menu: large corners on the menu's outer ends, small ones where cards meet.
 * In Material 3 it is just its items.
 */
@Composable
internal fun MenuGroup(first: Boolean, last: Boolean, content: @Composable ColumnScope.() -> Unit) {
    if (!app.maket.ui.theme.isExpressive) { Column(Modifier.fillMaxWidth(), content = content); return }
    val top = if (first) 20.dp else 8.dp
    val bottom = if (last) 20.dp else 8.dp
    Surface(
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = MaterialTheme.colorScheme.let { if (it.surface.luminance() < 0.5f) it.surfaceContainerHigh else it.surfaceContainerLow }, contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(bottom = if (last) 0.dp else 2.dp),
    ) { Column(Modifier.padding(vertical = MenuEdge), content = content) }
}

/** Drop-in for Material's DropdownMenuItem in this app's menus: same slots, the design's own height and shape. */
@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val fade = if (enabled) 1f else 0.38f
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().widthIn(max = 320.dp).menuItemInset().then(modifier).clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = menuItemHeight()).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onSurfaceVariant.copy(alpha = fade)) {
                Box(Modifier.widthIn(min = 24.dp), contentAlignment = Alignment.Center) { leadingIcon() }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
        }
        Box(Modifier.weight(1f)) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onSurface.copy(alpha = fade)) {
                androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.labelLarge) { text() }
            }
        }
        if (trailingIcon != null) {
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onSurfaceVariant.copy(alpha = fade)) { trailingIcon() }
        }
    }
}

/**
 * A dialog drawn over the app (through the sheet host) that scales in and fades out — even when its caller
 * simply stops showing it.
 */
@Composable
fun AnimatedDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    ModalMark(onDismissRequest)
    val host = LocalSheetHost.current
    if (host == null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest) { content() }
        return
    }
    val vis = remember { MutableTransitionState(false).apply { targetState = true } }
    val entry = remember { SheetEntry() }
    val body: @Composable () -> Unit = {
        val pull = rememberBackPull(vis.targetState, onDismissRequest)
        // (fading out, it no longer stands between the finger and the app)
        Box(Modifier.fillMaxSize().untouchable { !vis.targetState }) {
            AnimatedVisibility(vis, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismissRequest() },
                )
            }
            AnimatedVisibility(
                vis, Modifier.align(Alignment.Center).imePadding().padding(24.dp),
                // Material 3: fades in while easing up from 94 % (emphasized decelerate); Expressive: pops in on a
                // bouncy spatial spring from 80 %
                enter = if (app.maket.ui.Motion.expressive) fadeIn(tween(120)) + scaleIn(spring(dampingRatio = 0.68f, stiffness = 420f), initialScale = 0.8f)
                    else fadeIn(tween(150)) + scaleIn(tween(300, easing = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)), initialScale = 0.94f),
                exit = fadeOut(tween(150)) + scaleOut(tween(180), targetScale = if (app.maket.ui.Motion.expressive) 0.9f else 0.96f),
            ) { Box(Modifier.backCard(pull)) { content() } }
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
        // M3 dialog: 24 dp padding; the headline is centred only under a hero icon, else it starts at the edge
        Column(Modifier.padding(24.dp), horizontalAlignment = if (icon != null) Alignment.CenterHorizontally else Alignment.Start) {
            if (icon != null) {
                if (app.maket.ui.theme.isExpressive) {
                    // Expressive: the hero icon in a 56 dp container of its colour role (error for destructive)
                    val err = iconTint == MaterialTheme.colorScheme.error
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                            .background(if (err) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(icon, null, tint = if (err) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                } else androidx.compose.material3.Icon(icon, null, tint = iconTint)
                Spacer(Modifier.height(16.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = if (icon != null) TextAlign.Center else TextAlign.Start)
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
