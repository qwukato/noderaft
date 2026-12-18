package app.maket.ui.components

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import app.maket.ui.Haptic
import app.maket.ui.Haptics

/** Items of a segmented (grouped) list. */
class SegmentedScope {
    internal val items = mutableListOf<@Composable () -> Unit>()
    fun item(content: @Composable () -> Unit) {
        items += content
    }
}

/**
 * M3 Expressive segmented list: items sit in their own containers, separated by a 2 dp gap.
 * The group is fully rounded on the outside and only slightly rounded between items.
 */
@Composable
fun SegmentedGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    outer: Dp = 24.dp,
    inner: Dp = 6.dp,
    /** Material 3: a divider above the group (between groups on a page; off for the first one in a sheet). */
    topDivider: Boolean = true,
    content: SegmentedScope.() -> Unit,
) {
    val scope = SegmentedScope().apply(content)
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: a primary subheader, then the rows together in one filled card (surface container,
        // large 16 dp corners), split by inset dividers — calm, current, and still plain M3 parts
        val c = MaterialTheme.colorScheme
        Column(modifier.fillMaxWidth()) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            }
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.surfaceContainer)) {
                scope.items.forEachIndexed { i, item ->
                    if (i > 0) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.outlineVariant.copy(alpha = 0.6f))
                    item()
                }
            }
        }
        return
    }
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val n = scope.items.size
            scope.items.forEachIndexed { i, item ->
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) outer else inner,
                    topEnd = if (i == 0) outer else inner,
                    bottomStart = if (i == n - 1) outer else inner,
                    bottomEnd = if (i == n - 1) outer else inner,
                )
                // Each row knows its place, so its icon takes its own expressive shape and tone; a pressed row
                // rounds its corners out (M3 Expressive list shape morph)
                val press = remember { androidx.compose.runtime.mutableStateOf(false) }
                val k by androidx.compose.animation.core.animateFloatAsState(if (press.value) 1f else 0f, app.maket.ui.Motion.fastSpatial(), label = "segp")
                val r = { base: Dp -> base + (20.dp - base).coerceAtLeast(0.dp) * k }
                val live = RoundedCornerShape(
                    topStart = r(if (i == 0) outer else inner), topEnd = r(if (i == 0) outer else inner),
                    bottomStart = r(if (i == n - 1) outer else inner), bottomEnd = r(if (i == n - 1) outer else inner),
                )
                androidx.compose.runtime.CompositionLocalProvider(LocalSegmentIndex provides (title?.length ?: 0) + i, LocalSegmentPress provides press) {
                    Box(Modifier.fillMaxWidth().clip(live).background(color)) { item() }
                }
            }
        }
    }
}

/** Set by a row while it is pressed, so its segment can morph (Expressive). */
val LocalSegmentPress = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.MutableState<Boolean>?> { null }

/** The position of a row inside its segmented group (drives the Expressive icon shape and tone). */
val LocalSegmentIndex = androidx.compose.runtime.compositionLocalOf { 0 }

/** One row of a segmented list: tonal icon, title, supporting text and a trailing control. */
@Composable
fun SegmentedItem(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val segPress = LocalSegmentPress.current
    androidx.compose.runtime.SideEffect { segPress?.value = pressed }
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = ripple()) { Haptics.play(Haptic.TICK); onClick() } else Modifier)
            // M3 list item: 16 dp sides, 8 dp (one line) / 12 dp (two+ lines) top and bottom
            .padding(horizontal = 16.dp, vertical = if (e) 14.dp else if (supporting != null) 12.dp else 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(16.dp))
            } else if (icon != null && !e) {
                // Material 3: a plain 24 dp leading icon
                Icon(icon, null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
            } else if (icon != null) {
                // Expressive: the icon in a secondary-container circle that squares off while the row is pressed
                MorphAvatar(colors.secondaryContainer, pressed) {
                    Icon(icon, null, Modifier.size(22.dp), tint = colors.onSecondaryContainer)
                }
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = if (e) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                if (supporting != null) {
                    Text(supporting, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        if (below != null) {
            Spacer(Modifier.height(12.dp))
            below()
        }
    }
}

/**
 * A row of segments that never squeezes its labels. Each segment gets its natural width (label, icon, check, padding);
 * spare room is shared out evenly so the row spans its width, and when the natural widths don't fit, the row scrolls
 * sideways instead of shrinking text. A segment that grows (a check appearing, a press) pushes its neighbours aside.
 */
@Composable
internal fun FitRow(modifier: Modifier, height: Dp, gap: Dp, rowModifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val avail = constraints.maxWidth
        val scroll = androidx.compose.foundation.rememberScrollState()
        androidx.compose.ui.layout.Layout(content, Modifier.horizontalScroll(scroll).then(rowModifier)) { ms, _ ->
            val h = height.roundToPx()
            val g = gap.roundToPx()
            val nat = ms.map { it.maxIntrinsicWidth(h) }
            val total = nat.sum() + g * (ms.size - 1).coerceAtLeast(0)
            val w = if (avail == androidx.compose.ui.unit.Constraints.Infinity) total else maxOf(total, avail)
            val extra = w - total
            val n = ms.size.coerceAtLeast(1)
            val widths = nat.mapIndexed { i, x -> x + extra / n + (if (i < extra % n) 1 else 0) }
            val ps = ms.mapIndexed { i, m -> m.measure(androidx.compose.ui.unit.Constraints.fixed(widths[i].coerceAtLeast(0), h)) }
            layout(w, h) { var x = 0; ps.forEach { it.place(x, 0); x += it.width + g } }
        }
    }
}

/**
 * Pick one of a few options.
 *
 * Material 3: segmented buttons — one outlined pill, segments split by 1 dp outlines; the chosen one fills with
 * secondary container and a check slides in before its label, widening it (the label never shrinks).
 *
 * Material 3 Expressive: a connected button group — separate 2 dp-apart buttons, the chosen one primary and fully
 * round (shape morph), a pressed one swelling while its neighbours give way.
 */
@Composable
fun ConnectedToggle(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?>? = null,
    height: Dp = 48.dp,
    /** Something small after the segments (a related action), with a gap before it. */
    extra: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val h = if (e) height else minOf(height, 40.dp).coerceAtLeast(32.dp)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val large = MaterialTheme.typography.labelLarge
    val medium = MaterialTheme.typography.labelMedium
    val segments: @Composable (Modifier, Dp) -> Unit = { m, room ->
        // Fit before anything is cut: full padding → tighter padding → no icons → a smaller label. Each step is
        // only taken when the row still wouldn't fit; the label itself is never shortened.
        val level = remember(options, icons, room, e, selected) {
            val roomPx = with(density) { room.toPx() }
            (0..3).firstOrNull { lv ->
                val pad = with(density) { (if (lv == 0) (if (e) (if (options.size >= 4) 12.dp else 16.dp) else 12.dp) else if (lv == 3) 6.dp else 8.dp).toPx() }
                val style = if (lv == 3) medium else large
                val total = options.indices.sumOf { i ->
                    val label = options[i]
                    val text = if (label.isEmpty()) 0f else measurer.measure(label, style).size.width.toFloat()
                    val hasIcon = icons?.getOrNull(i) != null
                    val lead = with(density) {
                        when {
                            label.isEmpty() -> if (hasIcon) 22.dp.toPx() else 0f
                            lv >= 2 -> 0f
                            hasIcon -> (if (e) 28.dp else 26.dp).toPx()
                            !e && i == selected -> 26.dp.toPx()
                            else -> 0f
                        }
                    }
                    (2 * pad + text + lead).toDouble()
                } + with(density) { ((if (e) 2.dp else 0.dp) * (options.size - 1) + 4.dp).toPx() }
                total <= roomPx
            } ?: 3
        }
        FitRow(
            m, h, if (e) 2.dp else 0.dp,
            rowModifier = if (e) Modifier else Modifier.clip(CircleShape).border(1.dp, colors.outline, CircleShape),
        ) {
            options.forEachIndexed { i, label ->
                if (e) ExpressiveSegment(i, options.size, label, icons?.getOrNull(i), i == selected, h, level) { onSelect(i) }
                else M3Segment(i, label, icons?.getOrNull(i), i == selected, level) { onSelect(i) }
            }
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val full = maxWidth
        // In a narrow panel the extra action steps down a line, so the segments keep the whole width
        if (extra != null && options.size >= 4 && full < 320.dp) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                segments(Modifier.fillMaxWidth(), full)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { extra() }
            }
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            segments(Modifier.weight(1f), if (extra != null) full - 56.dp else full)
            if (extra != null) { Spacer(Modifier.width(8.dp)); extra() }
        }
    }
}

@Composable
private fun M3Segment(i: Int, label: String, icon: ImageVector?, on: Boolean, level: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) colors.secondaryContainer else Color.Transparent, app.maket.ui.Motion.effects(), label = "m3sb")
    val fg by animateColorAsState(if (on) colors.onSecondaryContainer else colors.onSurface, app.maket.ui.Motion.effects(), label = "m3sf")
    // The check grows in from nothing (M3: it takes the icon's place, or appears before a bare label)
    val check by androidx.compose.animation.core.animateFloatAsState(if (on && label.isNotEmpty() && level < 2) 1f else 0f, app.maket.ui.Motion.fastSpatial(), label = "m3sc")
    val showIcon = level < 2
    Row(
        Modifier
            .then(if (i > 0) Modifier.drawBehind { drawRect(colors.outline, size = androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height)) } else Modifier)
            .background(bg)
            .clickable { if (!on) { Haptics.play(Haptic.TICK); onClick() } }
            .padding(horizontal = if (level == 0) 12.dp else if (level == 3) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && label.isNotEmpty() && showIcon) {
            // Icon ↔ check, cross-faded in the same 18 dp slot
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(18.dp).graphicsLayer { alpha = 1f - check; scaleX = 1f - 0.4f * check; scaleY = scaleX }, tint = fg)
                Icon(androidx.compose.material.icons.Icons.Outlined.Check, null, Modifier.size(18.dp).graphicsLayer { alpha = check; scaleX = 0.6f + 0.4f * check; scaleY = scaleX }, tint = fg)
            }
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = fg)
        } else if (label.isNotEmpty()) {
            // A bare label: the check's slot opens up, widening the segment
            Box(Modifier.width((26 * check).dp).height(18.dp).graphicsLayer { alpha = check }, contentAlignment = Alignment.CenterStart) {
                if (check > 0.01f) Icon(androidx.compose.material.icons.Icons.Outlined.Check, null, Modifier.requiredSize(18.dp), tint = fg)
            }
        }
        if (label.isNotEmpty()) Text(label, style = if (level == 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ExpressiveSegment(i: Int, count: Int, label: String, icon: ImageVector?, on: Boolean, height: Dp, level: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val full = height / 2
    // Shape morph: inner corners round fully when chosen or pressed
    val innerR by animateDpAsState(if (on || pressed) full else 8.dp, app.maket.ui.Motion.fastSpatial(), label = "r")
    // Button-group press: the pressed button swells, its neighbours give way
    val grow by animateDpAsState(if (pressed) 10.dp else 0.dp, app.maket.ui.Motion.fastSpatial(), label = "grow")
    val bg by animateColorAsState(if (on) colors.primary else colors.surfaceContainerHighest, app.maket.ui.Motion.effects(), label = "bg")
    val fg by animateColorAsState(if (on) colors.onPrimary else colors.onSurfaceVariant, app.maket.ui.Motion.effects(), label = "fg")
    val first = i == 0
    val last = i == count - 1
    val shape = RoundedCornerShape(
        topStart = if (first) full else innerR, bottomStart = if (first) full else innerR,
        topEnd = if (last) full else innerR, bottomEnd = if (last) full else innerR,
    )
    Row(
        Modifier
            .clip(shape)
            .background(bg)
            .clickable(interactionSource = interaction, indication = ripple()) { if (!on) { Haptics.play(Haptic.TICK); onClick() } }
            .padding(horizontal = (if (level == 0) (if (count >= 4) 12.dp else 16.dp) else if (level == 3) 6.dp else 8.dp) + grow / 2),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && (level < 2 || label.isEmpty())) {
            Icon(icon, label.ifEmpty { null }, Modifier.size(if (label.isEmpty()) 22.dp else 20.dp), tint = fg)
            if (label.isNotEmpty()) Spacer(Modifier.width(8.dp))
        }
        if (label.isNotEmpty()) Text(label, style = if (level == 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, softWrap = false)
    }
}


/**
 * Pixel-style collapsing top bar. Expanded: a round tonal back button and a large title below it.
 * On scroll the title shrinks and glides up into the bar, next to the back button — it never slides away.
 */
@Composable
fun PixelTopBar(
    title: String,
    onBack: (() -> Unit)?,
    scroll: androidx.compose.material3.TopAppBarScrollBehavior,
    container: Color? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (!app.maket.ui.theme.isExpressive) { M3LargeTopBar(title, onBack, scroll, container, actions); return }
    val container = container ?: MaterialTheme.colorScheme.surfaceContainer
    val colors = MaterialTheme.colorScheme
    val density = androidx.compose.ui.platform.LocalDensity.current
    val expanded = 136.dp
    val collapsed = 64.dp
    val limit = with(density) { (collapsed - expanded).toPx() }
    androidx.compose.runtime.SideEffect {
        if (scroll.state.heightOffsetLimit != limit) scroll.state.heightOffsetLimit = limit
    }
    val f = scroll.state.collapsedFraction.coerceIn(0f, 1f)
    val h = androidx.compose.ui.unit.lerp(expanded, collapsed, f)
    // Expressive: the emphasized display style (heavier) for the big title
    val big = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
    Box(Modifier.fillMaxWidth().background(container).statusBarsPadding().height(h)) {
        if (onBack != null) {
            Box(
                Modifier
                    .padding(start = 12.dp, top = 12.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHighest)
                    .clickable { Haptics.play(Haptic.CLICK); onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack, app.maket.ui.tr("Back", "Назад"), tint = colors.onSurface, modifier = Modifier.size(22.dp))
            }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        // The title is laid out once at its big size and only moved/scaled on the GPU while collapsing:
        // no re-layout per frame, so it never shimmers or jumps
        Text(
            title, style = big, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 64.dp).graphicsLayer {
                val k = scroll.state.collapsedFraction.coerceIn(0f, 1f)
                val e = k * k * (3f - 2f * k)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                val sc = 1f + (22f / 36f - 1f) * e
                scaleX = sc; scaleY = sc
                translationX = androidx.compose.ui.unit.lerp(24.dp, if (onBack != null) 68.dp else 20.dp, e).toPx()
                translationY = androidx.compose.ui.unit.lerp(expanded - 16.dp - 44.dp, (collapsed - 44.dp * (22f / 36f)) / 2, e).toPx()
            },
        )
    }
}

/**
 * Material 3 large top app bar: 152 dp expanded (headline-medium title at the bottom, 16 dp in),
 * 64 dp collapsed (title large next to a plain navigation icon). Surface while expanded, surface container
 * once content scrolls under it.
 */
@Composable
private fun M3LargeTopBar(
    title: String,
    onBack: (() -> Unit)?,
    scroll: androidx.compose.material3.TopAppBarScrollBehavior,
    container: Color?,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val density = androidx.compose.ui.platform.LocalDensity.current
    val expanded = 152.dp
    val collapsed = 64.dp
    val limit = with(density) { (collapsed - expanded).toPx() }
    androidx.compose.runtime.SideEffect {
        if (scroll.state.heightOffsetLimit != limit) scroll.state.heightOffsetLimit = limit
    }
    val f = scroll.state.collapsedFraction.coerceIn(0f, 1f)
    val h = androidx.compose.ui.unit.lerp(expanded, collapsed, f)
    val bg = container ?: androidx.compose.ui.graphics.lerp(colors.surface, colors.surfaceContainer, (f * 3f).coerceAtMost(1f))
    val big = MaterialTheme.typography.headlineMedium
    val small = MaterialTheme.typography.titleLarge
    Box(Modifier.fillMaxWidth().background(bg).statusBarsPadding().height(h)) {
        if (onBack != null) {
            Box(Modifier.padding(start = 4.dp, top = 8.dp)) {
                androidx.compose.material3.IconButton(onClick = { Haptics.play(Haptic.CLICK); onBack() }) {
                    Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack, app.maket.ui.tr("Back", "Назад"), tint = colors.onSurface)
                }
            }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        val ratio = small.fontSize.value / big.fontSize.value
        val lineH = with(density) { big.lineHeight.toDp() }
        Text(
            title, style = big, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 64.dp).graphicsLayer {
                val k = scroll.state.collapsedFraction.coerceIn(0f, 1f)
                val e = k * k * (3f - 2f * k)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                val sc = 1f + (ratio - 1f) * e
                scaleX = sc; scaleY = sc
                // Expanded: 16 dp from the start, 28 dp above the bottom; collapsed: after the icon (56 dp) or at 16 dp
                translationX = androidx.compose.ui.unit.lerp(16.dp, if (onBack != null) 56.dp else 16.dp, e).toPx()
                translationY = androidx.compose.ui.unit.lerp(expanded - 28.dp - lineH, (collapsed - lineH * ratio) / 2, e).toPx()
            },
        )
    }
}

/**
 * The M3 filter chip: 32 dp, 8 dp corners, outlined when off; when chosen it fills with secondary container and a
 * check grows in before the label (the chip widens, the label never shrinks). Expressive: the chosen chip also
 * rounds into a pill (shape morph) on a bouncier spring.
 */
@Composable
fun TonalChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val p by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, app.maket.ui.Motion.fastSpatial(), label = "chip")
    val bg by animateColorAsState(if (selected) c.secondaryContainer else Color.Transparent, app.maket.ui.Motion.effects(), label = "chipbg")
    val fg by animateColorAsState(if (selected) c.onSecondaryContainer else c.onSurfaceVariant, app.maket.ui.Motion.effects(), label = "chipfg")
    val r = if (e) androidx.compose.ui.unit.lerp(8.dp, 16.dp, p.coerceIn(0f, 1f)) else 8.dp
    val shape = RoundedCornerShape(r)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides fg) {
        Row(
            modifier.height(32.dp).clip(shape).background(bg)
                .border(1.dp, c.outlineVariant.copy(alpha = 1f - p.coerceIn(0f, 1f)), shape)
                .clickable(onClick = onClick)
                .padding(start = if (leadingIcon != null) 8.dp else androidx.compose.ui.unit.lerp(16.dp, 8.dp, p.coerceIn(0f, 1f)), end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                // A chip with its own icon: the check takes the icon's place
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.graphicsLayer { alpha = 1f - p; scaleX = 1f - 0.4f * p; scaleY = scaleX }) { leadingIcon() }
                    Icon(androidx.compose.material.icons.Icons.Outlined.Check, null, Modifier.size(18.dp).graphicsLayer { alpha = p; scaleX = 0.6f + 0.4f * p; scaleY = scaleX })
                }
                Spacer(Modifier.width(8.dp))
            } else {
                Box(Modifier.width((26f * p.coerceAtLeast(0f)).dp).height(18.dp).graphicsLayer { alpha = p }, contentAlignment = Alignment.CenterStart) {
                    if (p > 0.01f) Icon(androidx.compose.material.icons.Icons.Outlined.Check, null, Modifier.requiredSize(18.dp))
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.labelLarge) {
                Box { ProvideLabel(fg, label) }
            }
        }
    }
}

@Composable
private fun ProvideLabel(color: Color, label: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides color) { label() }
}


/**
 * A switch. Expressive: the thumb carries a check when on (an ✕ when off), as the M3 Expressive switch shows it;
 * Material 3: the plain switch.
 */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val e = app.maket.ui.theme.isExpressive
    androidx.compose.material3.Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        thumbContent = if (!e) null else ({
            Icon(
                if (checked) androidx.compose.material.icons.Icons.Outlined.Check else androidx.compose.material.icons.Icons.Outlined.Close,
                null, Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize),
            )
        }),
    )
}

/**
 * Tabs for switching views inside a sheet.
 *
 * Material 3: scrollable primary tabs — label-wide underline indicator, divider below.
 * Material 3 Expressive: label pills on a tonal track; the chosen pill (secondary container) slides and stretches to
 * the next label on the expressive spatial spring, the label turning bold.
 */
@Composable
fun SheetTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    badge: (Int) -> Int = { 0 },
) {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        androidx.compose.material3.PrimaryScrollableTabRow(
            selectedTabIndex = selected, containerColor = Color.Transparent, edgePadding = 4.dp, modifier = modifier,
            divider = { androidx.compose.material3.HorizontalDivider(color = colors.outlineVariant) },
        ) {
            labels.forEachIndexed { i, t ->
                androidx.compose.material3.Tab(
                    selected = selected == i, onClick = { if (selected != i) { Haptics.play(Haptic.TICK); onSelect(i) } },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t, maxLines = 1, softWrap = false)
                            val b = badge(i)
                            if (b > 0) {
                                Spacer(Modifier.width(6.dp))
                                androidx.compose.material3.Badge(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) { Text("$b") }
                            }
                        }
                    },
                    selectedContentColor = colors.primary, unselectedContentColor = colors.onSurfaceVariant,
                )
            }
        }
        return
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val xs = remember(labels.size) { androidx.compose.runtime.mutableStateListOf<Float>().apply { repeat(labels.size) { add(0f) } } }
    val ws = remember(labels.size) { androidx.compose.runtime.mutableStateListOf<Float>().apply { repeat(labels.size) { add(0f) } } }
    val spring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.72f, stiffness = 420f)
    val x by androidx.compose.animation.core.animateFloatAsState(xs.getOrElse(selected) { 0f }, spring, label = "tabx")
    val w by androidx.compose.animation.core.animateFloatAsState(ws.getOrElse(selected) { 0f }, spring, label = "tabw")
    Box(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp).clip(CircleShape).background(colors.surfaceContainerHighest)
            .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
    ) {
        // The travelling pill
        // (in a box with the row's own padding, so both measure from the same edge)
        if (w > 0f) Box(Modifier.fillMaxHeight().padding(horizontal = 4.dp)) {
            Box(
                Modifier.padding(vertical = 4.dp).graphicsLayer { translationX = x }
                    .width(with(density) { w.toDp() }).fillMaxHeight().clip(CircleShape).background(colors.secondaryContainer),
            )
        }
        Row(Modifier.fillMaxHeight().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, t ->
                val on = i == selected
                val fg by animateColorAsState(if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, app.maket.ui.Motion.effects(), label = "tabfg")
                Row(
                    Modifier.fillMaxHeight().padding(vertical = 4.dp)
                        .onGloballyPositioned { c -> xs[i] = c.positionInParent().x; ws[i] = c.size.width.toFloat() }
                        .clip(CircleShape)
                        .clickable { if (!on) { Haptics.play(Haptic.TICK); onSelect(i) } }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        t, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, softWrap = false,
                        fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                    )
                    val b = badge(i)
                    if (b > 0) {
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.material3.Badge(containerColor = colors.primary, contentColor = colors.onPrimary) { Text("$b") }
                    }
                }
            }
        }
    }
}
