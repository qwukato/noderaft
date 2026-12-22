// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.theme.isExpressive

/*
 * The parts the Expressive design is put together from: hero buttons whose icon sits in a shape, tonal tiles beside
 * them, list rows with an icon in a shape of its own, headings of sheets, empty states, and the buttons of dialogs.
 * One family, so the menus, the home screen and the sheets speak the same way. Material 3 keeps its own plain parts.
 */

/** A container and what is drawn on it. */
data class Tone(val box: Color, val ink: Color)

/** The three container tones in turn: neighbours in a list never share one. */
@Composable
fun toneOf(i: Int): Tone {
    val c = MaterialTheme.colorScheme
    return when (((i % 3) + 3) % 3) {
        0 -> Tone(c.primaryContainer, c.onPrimaryContainer)
        1 -> Tone(c.secondaryContainer, c.onSecondaryContainer)
        else -> Tone(c.tertiaryContainer, c.onTertiaryContainer)
    }
}

/** The shape a list item at place [i] takes. */
fun shapeOf(i: Int): Radius = UiShapes.Avatars[((i % UiShapes.Avatars.size) + UiShapes.Avatars.size) % UiShapes.Avatars.size]

/**
 * The main thing to do here: a tall button, fully round, whose icon sits in a shape. Pressed, its corners tighten and
 * the shape rounds out and turns.
 */
@Composable
fun HeroButton(
    label: String, icon: ImageVector, modifier: Modifier = Modifier,
    line: String? = null,
    shape: Radius = UiShapes.Cookie9,
    tone: Tone = MaterialTheme.colorScheme.let { Tone(it.primary, it.onPrimary) },
    height: Dp = 64.dp,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) height / 4 else height / 2, Motion.fastSpatial(), label = "hero")
    val c = MaterialTheme.colorScheme
    val box by animateColorAsState(if (enabled) tone.box else c.onSurface.copy(alpha = 0.12f), Motion.effects(), label = "heroBox")
    val ink = if (enabled) tone.ink else c.onSurface.copy(alpha = 0.38f)
    val inset = (height - height * 0.6875f) / 2
    Row(
        modifier.height(height).clip(RoundedCornerShape(r.coerceAtLeast(0.dp))).background(box)
            .then(if (enabled) Modifier.slideTarget(label, onPick = onClick) else Modifier)
            .clickable(interactionSource = source, indication = ripple(), enabled = enabled && !busy, onClick = onClick)
            .padding(start = inset, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShapeAvatar(shape, if (enabled) tone.ink else c.onSurface.copy(alpha = 0.1f), pressed, size = height * 0.6875f) {
            if (busy) ExpressiveLoadingIndicator(size = height * 0.4f, color = tone.box)
            else Icon(icon, null, Modifier.size(height * 0.4f), tint = if (enabled) tone.box else ink)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f, fill = false)) {
            FitText(label, MaterialTheme.typography.titleMedium, ink)
            if (line != null) FitText(line, MaterialTheme.typography.bodySmall, ink.copy(alpha = 0.8f))
        }
    }
}

/** A hero's neighbour: a tonal square with one icon that rounds out while pressed. */
@Composable
fun HeroTile(
    icon: ImageVector, label: String, modifier: Modifier = Modifier,
    tone: Tone = MaterialTheme.colorScheme.let { Tone(it.tertiaryContainer, it.onTertiaryContainer) },
    size: Dp = 64.dp,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) size / 2 else size * 0.3125f, Motion.fastSpatial(), label = "tile")
    Tip(label) {
        Box(
            modifier.size(size).clip(RoundedCornerShape(r.coerceAtLeast(0.dp))).background(tone.box)
                .slideTarget(label, onPick = onClick).clickable(interactionSource = source, indication = ripple(), onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(size * 0.40625f), tint = tone.ink) }
    }
}

/** One action of [ActionTiles]. */
class ActionTile(val icon: ImageVector, val label: String, val tone: Tone, val enabled: Boolean = true, val onClick: () -> Unit)

/** The everyday actions of a menu as a row of coloured tiles; the pressed one rounds out and swells while the others give way. */
@Composable
fun ActionTiles(items: List<ActionTile>, modifier: Modifier = Modifier, height: Dp = 52.dp) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { a ->
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val k by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 800f), label = "at")
            var hold by remember { androidx.compose.runtime.mutableStateOf(false) }
            Box(
                Modifier.weight(1f + 0.18f * k.coerceAtLeast(0f)).height(height).clip(RoundedCornerShape(16.dp + (height / 2 - 16.dp) * k.coerceIn(0f, 1f)))
                    .background(if (a.enabled) a.tone.box else a.tone.box.copy(alpha = 0.4f))
                    .then(if (a.enabled) Modifier.slideTarget("ci:" + a.label, onPick = a.onClick) else Modifier)
                    .holdClickable(a.enabled, source, { hold = true }) { a.onClick() }
                    .semantics { contentDescription = a.label },
                contentAlignment = Alignment.Center,
            ) {
                HoldLabel(hold, a.label) { hold = false }
                Icon(a.icon, null, Modifier.size(24.dp), tint = if (a.enabled) a.tone.ink else a.tone.ink.copy(alpha = 0.38f))
            }
        }
    }
}

/** A row of a menu or a sheet: its icon in a shape that rounds out under the finger, the name and a line under it. */
@Composable
fun ShapedRow(
    icon: ImageVector, label: String, line: String? = null, modifier: Modifier = Modifier,
    shape: Radius = UiShapes.Cookie9, tone: Tone = toneOf(1),
    opensPage: Boolean = false, danger: Boolean = false, avatar: Dp = 44.dp, minHeight: Dp = 60.dp,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier.fillMaxWidth().menuItemInset().slideTarget(label, opensPage = opensPage, onPick = onClick).clickable(interactionSource = source, indication = ripple(), onClick = onClick)
            .heightIn(min = minHeight).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShapeAvatar(shape, if (danger) c.errorContainer else tone.box, pressed, size = avatar) { Icon(icon, null, Modifier.size(avatar / 2), tint = if (danger) c.onErrorContainer else tone.ink) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (danger) c.error else c.onSurface)
            if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        if (trailing != null) trailing()
        else if (opensPage) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.onSurfaceVariant)
    }
}

/** An icon in a shape that rolls into place when it appears: the mark of a sheet, a dialog, an empty place. */
@Composable
fun MarkShape(icon: ImageVector, shape: Radius, tone: Tone, size: Dp, modifier: Modifier = Modifier) {
    val k = remember { Animatable(0f) }
    LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.matchParentSize().graphicsLayer { val v = k.value; rotationZ = -110f * (1f - v); scaleX = 0.5f + 0.5f * v; scaleY = scaleX }
                .clip(PolarShape(shape)).background(tone.box),
        )
        Icon(icon, null, Modifier.size(size / 2).graphicsLayer { val v = k.value.coerceIn(0f, 1.2f); scaleX = 0.6f + 0.4f * v; scaleY = scaleX; alpha = v.coerceIn(0f, 1f) }, tint = tone.ink)
    }
}

/**
 * The heading of a sheet. Expressive: the sheet's mark in a shape, the emphasized headline and a line about it;
 * Material 3: the plain headline (and the line).
 */
@Composable
fun SheetHeading(
    title: String, icon: ImageVector, modifier: Modifier = Modifier,
    line: String? = null, shape: Radius = UiShapes.Cookie9, tone: Tone = toneOf(0),
    side: Dp = 24.dp, bottom: Dp = 12.dp,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val e = isExpressive
    Row(modifier.fillMaxWidth().padding(start = if (e) side - 4.dp else side, end = if (actions != null) side - 8.dp else side, bottom = bottom), verticalAlignment = Alignment.CenterVertically) {
        if (e) {
            MarkShape(icon, shape, tone, 52.dp)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = c.onSurface)
            if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        if (actions != null) { Spacer(Modifier.width(8.dp)); actions() }
    }
}

/** A drawing for an empty place: a large slowly turning shape with the icon, and two small ones floating by it. */
@Composable
fun EmptyArt(icon: ImageVector?, modifier: Modifier = Modifier, size: Dp = 132.dp, shape: Radius = UiShapes.Cookie12, content: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val t = rememberInfiniteTransition(label = "art")
    val f by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "spin")
    Box(modifier.size(size * 1.35f, size * 1.1f), contentAlignment = Alignment.Center) {
        BreathingShape(shape, c.primaryContainer, Modifier.size(size)) {
            if (content != null) content() else if (icon != null) Icon(icon, null, Modifier.size(size * 0.36f), tint = c.onPrimaryContainer)
        }
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = 0.dp, y = 6.dp).size(size * 0.3f)
                .graphicsLayer { translationY = (-5f + 10f * f) * density; rotationZ = -spin }.clip(PolarShape(UiShapes.Cookie4)).background(c.tertiaryContainer),
        )
        Box(
            Modifier.align(Alignment.BottomStart).offset(x = 6.dp, y = (-8).dp).size(size * 0.22f)
                .graphicsLayer { translationY = (5f - 10f * f) * density; rotationZ = spin }.clip(PolarShape(UiShapes.Burst)).background(c.secondary),
        )
    }
}

/** Nothing here yet: the drawing, a headline, a line and what to do about it. */
@Composable
fun EmptyState(icon: ImageVector?, title: String, text: String?, modifier: Modifier = Modifier, shape: Radius = UiShapes.Cookie12, art: (@Composable () -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyArt(icon, shape = shape, content = art)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
        if (text != null) {
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (action != null) { Spacer(Modifier.height(20.dp)); action() }
    }
}

/**
 * The two answers of a dialog. Expressive: a connected pair across the card, 56 dp tall — the seam between them opens
 * under the finger; Material 3: text buttons at the end, the destructive one in the error colour.
 */
@Composable
fun DialogButtons(dismiss: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit, danger: Boolean = false, enabled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    if (!isExpressive) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onDismiss) { Text(dismiss) }
            TextButton(onClick = onConfirm, enabled = enabled, colors = if (danger) androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = c.error) else androidx.compose.material3.ButtonDefaults.textButtonColors()) { Text(confirm) }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PairButton(dismiss, Tone(c.surfaceContainerHighest, c.onSurface), first = true, enabled = true, onClick = onDismiss)
        PairButton(confirm, if (danger) Tone(c.error, c.onError) else Tone(c.primary, c.onPrimary), first = false, enabled = enabled, onClick = onConfirm)
    }
}

@Composable
private fun RowScope.PairButton(label: String, tone: Tone, first: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val inner by animateDpAsState(if (pressed) 28.dp else 8.dp, Motion.fastSpatial(), label = "pair")
    val grow by animateFloatAsState(if (pressed) 1.08f else 1f, Motion.fastSpatial(), label = "pairW")
    val c = MaterialTheme.colorScheme
    val i = inner.coerceAtLeast(0.dp)
    Box(
        Modifier.weight(grow).height(56.dp)
            .clip(RoundedCornerShape(topStart = if (first) 28.dp else i, bottomStart = if (first) 28.dp else i, topEnd = if (first) i else 28.dp, bottomEnd = if (first) i else 28.dp))
            .background(if (enabled) tone.box else c.onSurface.copy(alpha = 0.12f))
            .clickable(interactionSource = source, indication = ripple(), enabled = enabled) { Haptics.play(Haptic.CLICK); onClick() }.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { FitText(label, MaterialTheme.typography.titleSmall, if (enabled) tone.ink else c.onSurface.copy(alpha = 0.38f)) }
}

/** The square a list row starts with (a letter, a swatch, an icon): a shape of its own in Expressive, soft corners in Material 3. */
@Composable
fun LeadingShape(color: Color, content: @Composable () -> Unit) {
    if (isExpressive) ShapeAvatar(shapeOf(LocalSegmentIndex.current), color, LocalSegmentPress.current?.value == true, size = 48.dp, content = content)
    else Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color), contentAlignment = Alignment.Center) { content() }
}
