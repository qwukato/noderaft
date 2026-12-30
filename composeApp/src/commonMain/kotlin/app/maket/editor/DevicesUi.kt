// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import app.maket.ui.components.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.HorizontalDivider
import app.maket.ui.components.meltingRow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.maket.model.Cut
import app.maket.model.DeviceKind
import app.maket.model.DeviceSpec
import app.maket.model.Devices
import app.maket.model.Fold
import app.maket.model.FramePreset
import app.maket.model.FramePresets
import app.maket.model.PresetGroup
import app.maket.model.title
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.tr
import kotlinx.coroutines.launch
import kotlin.math.min

/** Kinds a device list is filtered by. */
private fun DeviceKind.title(): String = when (this) {
    DeviceKind.IPHONE -> "iPhone"
    DeviceKind.ANDROID -> "Android"
    DeviceKind.TABLET -> tr("Tablets", "Планшеты")
    DeviceKind.COMPUTER -> tr("Computers", "Компьютеры")
    DeviceKind.WATCH -> tr("Watch", "Часы")
}

/**
 * A list that drops down out of its own header: what is in it and how much, then — unfolded — a filter and its rows.
 * Expressive: a card that grows, its header in the accent while open. Material 3: a filled card with a divider.
 */
@Composable
private fun DropList(icon: ImageVector, title: String, line: String, open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, Motion.fastSpatial(), label = "drop")
    val head by androidx.compose.animation.animateColorAsState(if (open && e) colors.secondaryContainer else if (e) colors.surfaceContainerHigh else colors.surfaceContainer, Motion.effects(), label = "dropHead")
    val ink = if (open && e) colors.onSecondaryContainer else colors.onSurface
    val shape = RoundedCornerShape(if (e) 24.dp else 16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (e) colors.surfaceContainerHigh else colors.surfaceContainer)) {
        Row(
            Modifier.fillMaxWidth().background(head).clickable { Haptics.play(Haptic.TICK); onToggle() }.heightIn(min = 72.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (e) Box(Modifier.size(40.dp).clip(CircleShape).background(if (open) colors.secondary else colors.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = if (open) colors.onSecondary else colors.onPrimaryContainer)
            } else Icon(icon, null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = if (e) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, color = ink)
                Text(line, style = MaterialTheme.typography.bodyMedium, color = if (open && e) colors.onSecondaryContainer else colors.onSurfaceVariant)
            }
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.KeyboardArrowDown, if (open) tr("Fold", "Свернуть") else tr("Unfold", "Развернуть"), Modifier.graphicsLayer { rotationZ = turn }, tint = ink)
            }
        }
        AnimatedVisibility(
            open,
            enter = expandVertically(Motion.intSizeSmooth, expandFrom = Alignment.Top) + fadeIn(Motion.effects()),
            exit = shrinkVertically(Motion.intSizeSmooth, shrinkTowards = Alignment.Top) + fadeOut(Motion.fastEffects()),
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                if (!e) HorizontalDivider(color = colors.outlineVariant)
                content()
            }
        }
    }
}

@Composable
private fun <T> FilterRow(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (k, l) -> app.maket.ui.components.TonalChip(k == selected, { Haptics.play(Haptic.TICK); onPick(k) }, label = { Text(l, maxLines = 1, softWrap = false) }) }
    }
}

@Composable
private fun DeviceRow(title: String, line: String, busy: Boolean = false, enabled: Boolean = true, picture: @Composable () -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled) { Haptics.play(Haptic.CLICK); onClick() }
            .heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) { picture() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (busy) app.maket.ui.components.ExpressiveLoadingIndicator(size = 28.dp) else Icon(Icons.Outlined.Add, tr("Add", "Добавить"), tint = colors.onSurfaceVariant)
        }
    }
}

/** A size drawn to scale: its outline, with what is cut out of the screen. */
@Composable
private fun SizePicture(p: FramePreset) {
    val colors = MaterialTheme.colorScheme
    val d = DeviceSpec.named(p.name)
    val fill = colors.primaryContainer; val line = colors.primary
    Canvas(Modifier.fillMaxSize().padding(4.dp)) {
        val k = min(size.width / p.w, size.height / p.h)
        withTransform({ translate((size.width - p.w * k) / 2f, (size.height - p.h * k) / 2f); scale(k, k, Offset.Zero) }) {
            val shape = d?.screenPath()
            if (shape != null) { drawPath(shape, fill); drawPath(shape, line, style = Stroke(1.5.dp.toPx() / k)) }
            else { drawRect(fill, size = Size(p.w, p.h)); drawRect(line, size = Size(p.w, p.h), style = Stroke(1.5.dp.toPx() / k)) }
        }
    }
}

/** The screens designs begin with most often, one tap each; every other size is in [FramesDrop]. */
@Composable
internal fun PopularScreens(onPick: (FramePreset) -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val list = remember { listOf("Android Compact", "Galaxy S26", "iPhone 17", "Post 1:1", "Story 9:16", "Desktop").mapNotNull { n -> FramePresets.firstOrNull { it.name == n } } }
    val names = list.map { it.title() }
    val name = app.maket.ui.components.fittingStyle(names.map { it.replace(' ', '\u00A0') }, MaterialTheme.typography.labelLarge, 90.dp)
    val row = androidx.compose.foundation.lazy.rememberLazyListState()
    app.maket.ui.components.LazyRow(Modifier.meltingRow(row), row, horizontalArrangement = Arrangement.spacedBy(if (e) 3.dp else 8.dp)) {
        items(list.size, key = { list[it].name }) { i ->
            val p = list[i]
            fun r(outer: Boolean) = if (!e) 12.dp else if (outer) 22.dp else 6.dp
            Column(
                Modifier.width(104.dp).clip(RoundedCornerShape(topStart = r(i == 0), bottomStart = r(i == 0), topEnd = r(i == list.lastIndex), bottomEnd = r(i == list.lastIndex)))
                    .background(if (e) app.maket.ui.components.cellColor() else app.maket.ui.theme.fillColor()).clickable { Haptics.play(Haptic.CLICK); onPick(p) }.padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp)) { SizePicture(p) }
                Spacer(Modifier.height(6.dp))
                Text(names[i], style = name, color = colors.onSurface, maxLines = 1, softWrap = false)
                Text("${fmt(p.w)} × ${fmt(p.h)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A mockup in small, with a tint for its screen. */
@Composable
private fun MockPicture(d: DeviceSpec, finish: MockFinish) {
    val colors = MaterialTheme.colorScheme
    val b = remember(d) { d.mockBounds() }
    val screen = Brush.linearGradient(listOf(colors.primaryContainer, colors.tertiaryContainer))
    Canvas(Modifier.fillMaxSize()) {
        val k = min(size.width / b.width, size.height / b.height)
        withTransform({ translate((size.width - b.width * k) / 2f, (size.height - b.height * k) / 2f); scale(k, k, Offset.Zero); translate(-b.left, -b.top) }) {
            drawDevice(d, finish, hole = false, cuts = false, shells = 4)
            drawPath(d.screenPath(), screen)
            drawCuts(d)
        }
    }
}

/** "Frames": every size there is, dropped down and filtered by kind. */
@Composable
internal fun FramesDrop(open: Boolean, onToggle: () -> Unit, onPick: (FramePreset) -> Unit) {
    val groups = remember {
        DeviceKind.entries.map { k -> k.name to FramePresets.filter { DeviceSpec.named(it.name)?.kind == k } } +
            listOf(PresetGroup.SOCIAL, PresetGroup.PRINT, PresetGroup.OTHER).map { g -> g.name to FramePresets.filter { it.group == g } }
    }
    var kind by remember { mutableStateOf(DeviceKind.IPHONE.name) }
    DropList(app.maket.ui.icons.MaketIcons.Frame, tr("Frames by size", "Фреймы по размеру"), tr("${FramePresets.size} sizes: devices, social, print", "${FramePresets.size} размеров: устройства, соцсети, печать"), open, onToggle) {
        FilterRow(groups.map { (k, _) -> k to (DeviceKind.entries.firstOrNull { it.name == k }?.title() ?: PresetGroup.valueOf(k).title()) }, kind) { kind = it }
        groups.first { it.first == kind }.second.forEach { p ->
            androidx.compose.runtime.key(p.name) { DeviceRow(p.title(), "${fmt(p.w)} × ${fmt(p.h)}", picture = { SizePicture(p) }) { onPick(p) } }
        }
    }
}

private fun DeviceSpec.note(): String {
    val size = "${fmt(w)} × ${fmt(h)}"
    val what = when {
        fold != Fold.NONE -> tr("folding", "складной")
        cut is Cut.Pill -> tr("island", "остров")
        cut is Cut.Hole -> tr("camera hole", "вырез под камеру")
        cut is Cut.Notch -> tr("notch", "чёлка")
        bars > 0f -> tr("round button", "кнопка под экраном")
        else -> null
    }
    return if (what == null) size else "$size · $what"
}

/** What the last mockup was made of: the next one starts with it. */
internal var lastMockFinish by mutableStateOf(MockFinish.GRAPHITE)

/** Whether devices are put on the canvas as objects of their own rather than around a screen. */
internal var mockAsObject by mutableStateOf(false)

/** "Device mockups": a body for every device, in the finish picked on top. */
@Composable
internal fun MockupsDrop(state: EditorState, open: Boolean, onToggle: () -> Unit, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    val fits = state.selectedNodes.singleOrNull()?.let { DeviceSpec.matching(it.w, it.h, it.name) }
    var kind by remember { mutableStateOf(fits?.kind ?: DeviceKind.IPHONE) }
    DropList(Icons.Outlined.Smartphone, tr("Device mockups", "Рамки устройств"), tr("${Devices.size} devices, PNG at full size", "${Devices.size} устройств, PNG в полном размере"), open, onToggle) {
        // The finish: swatches of the metal, the name of the picked one under them (beside them it has no room in a narrow panel)
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MockFinish.entries.forEach { f ->
                val on = f == lastMockFinish
                Box(
                    Modifier.size(40.dp).clip(CircleShape).border(if (on) 2.dp else 0.dp, if (on) colors.primary else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
                        .clickable { Haptics.play(Haptic.TICK); lastMockFinish = f }.padding(4.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(f.light, androidx.compose.ui.graphics.lerp(f.dark, f.light, 0.45f), f.dark)))
                        .border(1.dp, colors.outlineVariant, CircleShape).semantics { contentDescription = f.title },
                    contentAlignment = Alignment.Center,
                ) { if (on) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = if (f.light.red + f.dark.red > 1.2f) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White) }
            }
        }
        Text(lastMockFinish.title, style = MaterialTheme.typography.labelLarge, color = colors.onSurface, modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 6.dp))
        app.maket.ui.components.ConnectedToggle(
            listOf(tr("Around a screen", "Вокруг экрана"), tr("As an object", "Как объект")), if (mockAsObject) 1 else 0,
            { mockAsObject = it == 1; Haptics.play(Haptic.TICK) }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), height = 40.dp,
        )
        // The screen whose picture the object can carry: the picked one
        val shown = state.selectedNodes.singleOrNull()?.takeIf { it.type == app.maket.model.NodeType.FRAME && it.parentId == null }
        Text(
            if (!mockAsObject) tr("The body goes around the picked screen, or comes with a new one.", "Корпус встанет вокруг выбранного экрана или появится вместе с новым.")
            else if (shown != null) tr("An ordinary layer: move, size and turn it anywhere. Its screen will show “${shown.name}” live.", "Обычный слой: двигайте, растягивайте и вращайте где угодно. На экране будет «${shown.name}» вживую.")
            else tr("An ordinary layer: move, size and turn it anywhere. Give its screen a picture, a colour or a live screen of the design.", "Обычный слой: двигайте, растягивайте и вращайте где угодно. Экрану можно дать картинку, цвет или живой экран из макета."),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        FilterRow(DeviceKind.entries.map { it to it.title() }, kind) { kind = it }
        Devices.filter { it.kind == kind }.sortedByDescending { it === fits }.forEach { d ->
            androidx.compose.runtime.key(d.id) {
                val name = FramePresets.firstOrNull { it.name == d.name }?.title() ?: d.name
                DeviceRow(name, if (d === fits && !mockAsObject) tr("Fits the selected frame", "Подходит выбранному фрейму") else d.note(), busy = busy == d.id, enabled = busy == null, picture = { MockPicture(d, lastMockFinish) }) {
                    busy = d.id
                    scope.launch { if (mockAsObject) state.addMockupObject(d, lastMockFinish, shown) else state.addMockup(d, lastMockFinish); busy = null; onDone() }
                }
            }
        }
    }
}
