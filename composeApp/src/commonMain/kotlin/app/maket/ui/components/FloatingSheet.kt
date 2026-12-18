package app.maket.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Height of a sheet that starts as a floating card and turns into a full sheet as it is pulled up
 * (and back). One animatable drives everything, so the motion follows the finger without jumps.
 */
@Stable
class MorphSheetState(private val scope: CoroutineScope, private val onClosed: () -> Unit) {
    val height = Animatable(0f)
    var halfPx by mutableStateOf(0f)
    var fullPx by mutableStateOf(0f)
    var closing by mutableStateOf(false)
        private set

    /** 0 = floating card, 1 = full sheet. */
    val morph: Float get() = if (fullPx <= halfPx) 0f else ((height.value - halfPx) / (fullPx - halfPx)).coerceIn(0f, 1f)
    val isFull: Boolean get() = height.value >= fullPx - 1f

    // Opening and settling: Expressive lands with a small bounce (default spatial spring), Material 3 glides in
    // critically damped; closing never bounces in either
    private val motion get() = if (app.maket.ui.Motion.expressive) spring<Float>(dampingRatio = 0.82f, stiffness = 380f) else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f)
    private val closeMotion = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f)

    /** Px for the M3 sheet thresholds (125 dp/s, 56 dp); set by the surface from the density. */
    var velocityThreshold = 400f
    var positionalThreshold = 160f

    /** Height when the current drag began, so a release knows which way, and how far, it went. */
    private var dragStart = 0f
    var dragging = false
        private set

    fun dragBy(delta: Float) {
        if (closing) return
        if (!dragging) { dragging = true; dragStart = height.value }
        // Applied right away (not on the next dispatch): several moves within a frame would otherwise read the same
        // stale height and drop part of the drag
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { height.snapTo((height.value - delta).coerceIn(0f, fullPx)) }
    }

    /**
     * Settles like the M3 bottom sheet: a flick (over 125 dp/s) goes on to the next anchor that way — full, half or
     * closed; a slow release goes to the next anchor once it has been pulled 56 dp past the one it left, else back.
     */
    fun settle(velocity: Float) {
        val wasDragging = dragging
        dragging = false
        if (closing) return
        val h = height.value
        val anchors = listOf(0f, halfPx, fullPx).distinct().sorted()
        val above = anchors.firstOrNull { it > h + 0.5f }
        val below = anchors.lastOrNull { it < h - 0.5f }
        val at = anchors.firstOrNull { kotlin.math.abs(it - h) <= 0.5f }
        val target = when {
            at != null && !wasDragging -> at
            velocity < -velocityThreshold -> above ?: fullPx
            velocity > velocityThreshold -> below ?: 0f
            at != null -> at
            h >= dragStart -> if (above != null && below != null && h - below > positionalThreshold) above else below ?: fullPx
            else -> if (above != null && below != null && above - h > positionalThreshold) below else above ?: 0f
        }
        if (target <= 0.5f) close(velocity) else {
            if (target != h) Haptics.play(Haptic.GESTURE_THRESHOLD)
            scope.launch { height.animateTo(target, if (target >= fullPx) closeMotion else motion, initialVelocity = -velocity) }
        }
    }

    fun open() { scope.launch { height.animateTo(halfPx, motion) } }

    fun expand() { scope.launch { height.animateTo(fullPx, closeMotion) } }

    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        scope.launch {
            height.animateTo(0f, closeMotion, initialVelocity = -velocity.coerceAtLeast(0f))
            onClosed()
        }
    }

    val nested = object : NestedScrollConnection {
        // The list moved in this gesture: a pull down that reaches its top keeps being a scroll, it doesn't turn
        // into dragging the sheet halfway (that is what made the list stick under the finger)
        private var listMoved = false
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // Finger up: grow the sheet first, then let the content scroll
            if (available.y < 0f && height.value < fullPx - 0.5f && source == NestedScrollSource.UserInput && !closing) {
                val room = fullPx - height.value
                val use = maxOf(available.y, -room)
                dragBy(use)
                return Offset(0f, use)
            }
            // Finger down while the sheet is already moving: keep moving the sheet, not the list
            if (available.y > 0f && dragging && source == NestedScrollSource.UserInput && !closing) {
                dragBy(available.y)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // Content is at its top and the finger keeps going down: shrink the sheet
            if (source == NestedScrollSource.UserInput && consumed.y != 0f) listMoved = true
            if (available.y > 0f && source == NestedScrollSource.UserInput && !listMoved && !closing) {
                dragBy(available.y)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            listMoved = false
            // Only a gesture that moved the sheet settles it; a plain list fling stays the list's
            if (!dragging) return Velocity.Zero
            settle(available.y)
            return available
        }
    }
}

@Composable
fun rememberMorphSheetState(onClosed: () -> Unit): MorphSheetState {
    val scope = rememberCoroutineScope()
    return remember { MorphSheetState(scope, onClosed) }
}

/** Lets sheet content close its sheet with the exit animation. */
val LocalSheetClose = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * The sheet itself, for a parent of size [maxHeight]. Content is laid out once at full height and only
 * revealed by the card, so pulling it never re-measures lists — the motion stays smooth.
 */
@Composable
fun MorphSheetSurface(
    state: MorphSheetState,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    halfFraction: Float = 0.55f,
    topGap: Dp = 8.dp,
    // Over the canvas the sheet takes the chrome tone (it would vanish into the grey otherwise); modal sheets pass
    // the M3 surface-container-low over their scrim
    container: Color = app.maket.ui.theme.chromeColor(),
    content: @Composable ColumnScope.(dragHandle: Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fullDp = maxHeight - topGap
    LaunchedEffect(maxHeight, halfFraction) {
        state.velocityThreshold = with(density) { 125.dp.toPx() }
        state.positionalThreshold = with(density) { 56.dp.toPx() }
        state.fullPx = with(density) { fullDp.toPx() }
        state.halfPx = with(density) { (maxHeight * halfFraction).toPx() }.coerceAtMost(state.fullPx)
        if (state.height.value == 0f && !state.closing) state.open()
        else if (!state.closing) state.height.snapTo(state.height.value.coerceAtMost(state.fullPx))
    }
    val h = with(density) { state.height.value.toDp() }
    val drag = Modifier.draggable(
        rememberDraggableState { d -> state.dragBy(d) },
        Orientation.Vertical,
        onDragStopped = { v -> state.settle(v) },
    )
    Surface(
        modifier = modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .height(h)
            .nestedScroll(state.nested),
        // M3 bottom sheet: edge to edge, extra-large (28 dp) top corners, square at the bottom edge
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = container,
        shadowElevation = 3.dp,
    ) {
        Column(
            Modifier
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .requiredHeight(fullDp)
                .padding(bottom = nav),
        ) {
            SheetHandle(drag)
            val scope = this
            CompositionLocalProvider(LocalSheetClose provides { state.close() }, LocalSheetDragArea provides Modifier.sheetDragArea(state)) {
                content(scope, drag)
            }
        }
    }
}

/**
 * Lets the non-scrolling parts of a sheet (header, search, tabs, chip rows) pull it up or down even though they are
 * full of buttons: once a touch clearly moves vertically, the sheet takes the gesture (buttons are not pressed);
 * taps, and sideways scrolls of chip rows, still go to the buttons.
 */
fun Modifier.sheetDragArea(state: MorphSheetState): Modifier = this.pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var dragging = false
        var dy = 0f
        var dx = 0f
        val slop = viewConfiguration.touchSlop
        try {
        while (true) {
            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(ch.uptimeMillis, ch.position)
            if (!ch.pressed) {
                if (dragging) { ch.consume(); state.settle(tracker.calculateVelocity().y) }
                break
            }
            if (ch.isConsumed && !dragging) break
            val d = ch.position - ch.previousPosition
            if (!dragging) {
                dy += d.y; dx += d.x
                if (kotlin.math.abs(dx) > slop && kotlin.math.abs(dx) > kotlin.math.abs(dy)) break
                if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.2f) dragging = true
            }
            if (dragging) {
                state.dragBy(d.y)
                ch.consume()
            }
        }
        } finally {
            // A gesture cut off midway (cancelled, the touch stolen) still lands the sheet on an anchor
            if (state.dragging) state.settle(0f)
        }
    }
}

/** The drag area of the sheet around this content (see [sheetDragArea]); nothing outside a morphing sheet. */
val LocalSheetDragArea = androidx.compose.runtime.compositionLocalOf<Modifier> { Modifier }

/** Holds the open floating sheets; they are drawn above the app in the same window (no system dialog). */
class SheetHostState {
    val entries = androidx.compose.runtime.mutableStateListOf<SheetEntry>()
    /** Always drawn above [entries] (notices). */
    val top = androidx.compose.runtime.mutableStateListOf<SheetEntry>()
}

class SheetEntry {
    var content by mutableStateOf<@Composable () -> Unit>({})
    /** The sheet's motion, so the host can finish its slide-out if the caller drops it mid-way. */
    var sheet: MorphSheetState? = null
    /** Removed by its caller while still on screen: the host plays the exit, then forgets it. */
    var ghost by mutableStateOf(false)
}

val LocalSheetHost = staticCompositionLocalOf<SheetHostState?> { null }

/**
 * Put once around the whole app: sheets render here, over everything, edge to edge — the scrim covers the
 * status and navigation bars like any modal surface, with no separate platform window.
 */
@Composable
fun SheetHost(content: @Composable () -> Unit) {
    val host = remember { SheetHostState() }
    CompositionLocalProvider(LocalSheetHost provides host) {
        Box(Modifier.fillMaxSize()) {
            content()
            host.entries.toList().forEach { e ->
                androidx.compose.runtime.key(e) {
                    e.content()
                    if (e.ghost) androidx.compose.runtime.LaunchedEffect(e) {
                        // A sheet closed from outside (a flag flipped) still slides away instead of blinking out
                        runCatching { e.sheet?.height?.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 900f)) }
                        host.entries -= e
                    }
                }
            }
            host.top.toList().forEach { e -> androidx.compose.runtime.key(e) { e.content() } }
        }
    }
}

/**
 * Modal floating sheet: opens as a card at about half height, pull it up (or scroll its content) to make it
 * a full sheet, pull down to go back and close. Drop-in replacement for ModalBottomSheet.
 */
@Composable
fun FloatingSheet(
    onDismissRequest: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    halfFraction: Float = 0.55f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberMorphSheetState(onDismissRequest)
    val host = LocalSheetHost.current
    val body: @Composable () -> Unit = {
        app.maket.platform.PlatformBackHandler(true) { state.close() }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Scrim fades with the sheet; tapping it closes
            val fullPx = with(LocalDensity.current) { maxHeight.toPx() }
            val alpha = if (fullPx > 0f) (state.height.value / (fullPx * halfFraction)).coerceIn(0f, 1f) else 0f
            Box(
                Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }.background(Color.Black.copy(alpha = 0.32f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { state.close() }
            )
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            MorphSheetSurface(
                state, maxHeight, Modifier.align(Alignment.BottomCenter),
                halfFraction = halfFraction, container = containerColor, topGap = top + 8.dp,
            ) { _ -> content(this) }
        }
    }
    if (host != null) {
        val entry = remember { SheetEntry().also { it.content = body; it.sheet = state } }
        androidx.compose.runtime.SideEffect { entry.content = body }
        androidx.compose.runtime.DisposableEffect(host) {
            host.entries += entry
            onDispose {
                if (!state.closing && state.height.value > 1f) entry.ghost = true
                else host.entries -= entry
            }
        }
    } else {
        Dialog(onDismissRequest = { state.close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            app.maket.platform.DialogNoDim()
            body()
        }
    }
}

/** The M3 drag handle: 32 × 4 dp, on-surface-variant at 40 %, 16 dp above and below; the whole strip drags. */
@Composable
fun SheetHandle(drag: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxWidth().height(36.dp).then(drag)
            .then(if (onClick != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
    }
}
