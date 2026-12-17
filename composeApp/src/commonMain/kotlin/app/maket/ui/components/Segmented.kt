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
    content: SegmentedScope.() -> Unit,
) {
    val scope = SegmentedScope().apply(content)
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
                Box(Modifier.fillMaxWidth().clip(shape).background(color)) { item() }
            }
        }
    }
}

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
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { Haptics.play(Haptic.TICK); onClick() } else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(16.dp))
            } else if (icon != null) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(22.dp), tint = colors.onSecondaryContainer)
                }
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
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
 * M3 Expressive connected button group for picking one option.
 * The chosen segment turns fully round and takes the primary colour; the rest keep tight inner corners.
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
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val full = height / 2
            val innerR by animateDpAsState(if (on || pressed) full else 8.dp, spring(dampingRatio = 0.8f, stiffness = 700f), label = "r")
            val bg by animateColorAsState(if (on) colors.primary else colors.surfaceContainerHighest, label = "bg")
            val fg by animateColorAsState(if (on) colors.onPrimary else colors.onSurfaceVariant, label = "fg")
            val first = i == 0
            val last = i == options.lastIndex
            val shape = RoundedCornerShape(
                topStart = if (first) full else innerR,
                bottomStart = if (first) full else innerR,
                topEnd = if (last) full else innerR,
                bottomEnd = if (last) full else innerR,
            )
            // Width follows the label (longer words get more room) and the selected item swells a little — M3 Expressive
            val w by androidx.compose.animation.core.animateFloatAsState(
                (if (label.isEmpty()) 4f else label.length.coerceIn(3, 14).toFloat() + 3f) * (if (on && options.size > 2) 1.18f else 1f),
                spring(dampingRatio = 0.8f, stiffness = 500f), label = "w",
            )
            Row(
                Modifier
                    .weight(w)
                    .height(height)
                    .clip(shape)
                    .background(bg)
                    .clickable(interactionSource = interaction, indication = ripple()) {
                        if (!on) {
                            Haptics.play(Haptic.TICK)
                            onSelect(i)
                        }
                    }
                    .padding(horizontal = if (options.size >= 4) 4.dp else 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ic = icons?.getOrNull(i)
                if (ic != null) {
                    Icon(ic, label.ifEmpty { null }, Modifier.size(if (label.isEmpty()) 20.dp else 18.dp), tint = fg)
                    if (label.isNotEmpty()) Spacer(Modifier.width(8.dp))
                }
                // Never cut off ("Angul…"): a long word steps its size down to fit the segment
                if (label.isNotEmpty()) {
                    val st = MaterialTheme.typography.labelLarge
                    androidx.compose.foundation.text.BasicText(
                        label, style = st.copy(color = fg), maxLines = 1,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = st.fontSize, stepSize = 0.5.sp),
                    )
                }
            }
        }
        if (extra != null) { Spacer(Modifier.width(6.dp)); extra() }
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
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    actions: @Composable RowScope.() -> Unit = {},
) {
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
    val big = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, lineHeight = 44.sp)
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

/** The M3 filter chip: 32 dp, small corners, outlined when off, secondary container (no outline) when on. */
@Composable
fun TonalChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier.height(32.dp),
        leadingIcon = leadingIcon,
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.material3.FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = c.outlineVariant, selectedBorderColor = Color.Transparent, borderWidth = 1.dp,
        ),
        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = c.onSurfaceVariant,
            iconColor = c.onSurfaceVariant,
            selectedContainerColor = c.secondaryContainer,
            selectedLabelColor = c.onSecondaryContainer,
            selectedLeadingIconColor = c.onSecondaryContainer,
        ),
    )
}
