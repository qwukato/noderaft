// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.model.SoundClip
import app.maket.platform.canFilm
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.AppSwitch
import app.maket.ui.components.NumberField
import app.maket.ui.components.TipIconButton
import app.maket.ui.tr
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The sounds of the open timeline, a row each, under the layers; and the way to add one. */
@Composable
internal fun SoundRows(state: EditorState, axis: Axis, axisNow: () -> Axis, gutter: Dp, h: Dp, compact: Boolean) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val scope = rememberCoroutineScope()
    val on = colors.secondaryContainer.copy(alpha = if (e) 0.7f else 0.5f)
    for (c in desk.line.sounds) androidx.compose.runtime.key(c.id) {
        val picked = desk.sound == c.id
        Row(Modifier.fillMaxWidth().height(h).then(if (picked) Modifier.background(on) else Modifier)) {
            Row(
                Modifier.width(gutter).fillMaxSize().clickable { Haptics.play(Haptic.TICK); if (picked) desk.pane = MotionPane.LAYER else desk.pickSound(c.id) }.padding(start = if (compact) 4.dp else 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (c.off) Icons.Outlined.VisibilityOff else Icons.Outlined.MusicNote, null, Modifier.padding(horizontal = 2.dp).size(16.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text(c.name.ifEmpty { tr("Sound", "Звук") }, style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, color = if (picked) colors.onSecondaryContainer else colors.onSurface, maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
            SoundTrack(state, c, axis, axisNow, picked, Modifier.weight(1f).fillMaxSize())
        }
    }
    if (canFilm) Row(
        Modifier.width(gutter).height(h).clickable { Haptics.play(Haptic.CLICK); desk.addSound(scope) }.padding(start = if (compact) 6.dp else 10.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = colors.primary); Spacer(Modifier.width(6.dp))
        Text(if (compact) tr("Sound", "Звук") else tr("Add a sound", "Добавить звук"), Modifier.semantics { contentDescription = tr("Add a sound", "Добавить звук") }, style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, color = colors.primary, maxLines = 1, softWrap = false)
    }
}

/** One sound over time: how loud it is, where it begins and ends, how it comes and goes. */
@Composable
private fun SoundTrack(state: EditorState, c: SoundClip, axis: Axis, axisNow: () -> Axis, picked: Boolean, modifier: Modifier) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val wave = SoundBank.wave(c.file); val line = desk.line
    val now by rememberUpdatedState(c); val pickedNow by rememberUpdatedState(picked)
    val density = LocalDensity.current
    Canvas(
        modifier.clipToBounds().semantics { contentDescription = c.name }.pointerInput(c.id) {
            awaitEachGesture {
                val d = awaitFirstDown(requireUnconsumed = false); val touch = d.type != PointerType.Mouse
                val a = axisNow(); val c0 = now; val x0 = a.x(c0.at); val x1 = a.x(c0.at + c0.lasts); val reach = (if (touch) 20.dp else 8.dp).toPx()
                val inside = d.position.x in x0 - (if (pickedNow) reach else 4f)..x1 + (if (pickedNow) reach else 4f)
                val edge = if (!inside || touch && !pickedNow) 0 else if (abs(d.position.x - x0) < min(reach, max((x1 - x0) / 3f, 4f)) || d.position.x < x0) -1 else if (abs(d.position.x - x1) < min(reach, max((x1 - x0) / 3f, 4f)) || d.position.x > x1) 1 else 0
                var going = false; var last = Float.NaN
                fun near(t: Float, free: Boolean): Float {
                    if (free) return t.roundToInt().toFloat()
                    val th = with(density) { 7.dp.toPx() } / a.k
                    val at = (desk.stops(emptySet()) + listOf(desk.time, 0f, line.length) + desk.line.sounds.filter { it.id != c0.id }.flatMap { listOf(it.at, it.at + it.lasts) }).minByOrNull { abs(it - t) }
                    return if (at != null && abs(at - t) < th) at else desk.snapped(t)
                }
                while (true) {
                    val ev = awaitPointerEvent(); val p = ev.changes.firstOrNull { it.id == d.id } ?: break
                    if (!p.pressed) {
                        if (!going) {
                            p.consume(); Haptics.play(Haptic.TICK)
                            if (inside) { if (pickedNow) desk.pane = MotionPane.LAYER else desk.pickSound(c0.id) } else if (desk.sound != null) desk.pickSound(null) else desk.seek(desk.snapped(a.t(p.position.x).coerceIn(0f, desk.line.length)))
                        }
                        break
                    }
                    val dx = p.position.x - d.position.x; val dy = p.position.y - d.position.y
                    if (!going) {
                        val slop = if (touch) viewConfiguration.touchSlop else 3.dp.toPx()
                        if (abs(dx) < slop && abs(dy) < slop) continue
                        if (!inside || touch && abs(dy) > abs(dx)) return@awaitEachGesture
                        going = true; desk.pickSound(c0.id); Haptics.play(Haptic.TICK)
                    }
                    val by = dx / a.k; val free = ev.keyboardModifiers.isCtrlPressed; val long = c0.lasts
                    val t = when (edge) {
                        -1 -> near(c0.at + by, free).coerceIn(max(0f, c0.at - c0.from), c0.at + long - 50f)
                        1 -> near(c0.at + long + by, free).coerceIn(c0.at + 50f, c0.at + c0.length - c0.from)
                        else -> { val s = near(c0.at + by, free); val z = near(c0.at + long + by, free); (if (abs(s - c0.at - by) <= abs(z - c0.at - long - by)) s else z - long).coerceAtLeast(0f) }
                    }
                    if (t != last) {
                        last = t
                        desk.editSound(c0.id, "motion-sound") { when (edge) { -1 -> it.copy(at = t, from = c0.from + (t - c0.at), to = c0.from + long); 1 -> it.copy(from = c0.from, to = c0.from + (t - c0.at)); else -> it.copy(at = t) } }
                    }
                    p.consume()
                }
            }
        },
    ) {
        val x0 = axis.x(c.at); val x1 = axis.x(c.at + c.lasts)
        val end = axis.x(line.length)
        val bar = size.height - 10.dp.toPx(); val top = (size.height - bar) / 2f; val r = CornerRadius(if (e) 12.dp.toPx() else 4.dp.toPx())
        if (x1 > 0f && x0 < size.width) {
            val o = Offset(x0, top); val z = Size(max(x1 - x0, 6f), bar); val dim = if (c.off) 0.4f else 1f
            drawRoundRect(colors.tertiaryContainer.copy(alpha = dim), o, z, r)
            if (wave != null && wave.isNotEmpty()) clipPath(Path().apply { addRoundRect(RoundRect(x0, top, x0 + z.width, top + bar, r)) }) {
                val step = 3.dp.toPx(); val w = 1.5.dp.toPx(); val mid = top + bar / 2f; val ink = colors.onTertiaryContainer.copy(alpha = 0.75f * dim)
                var x = x0 + step
                if (x < 0f) x += ((-x) / step).toInt() * step
                while (x < min(x1, size.width)) {
                    val t = c.from + (x - x0) / axis.k; val i = (t / 1000f * SoundBank.PER_SECOND).toInt(); val j = ((t + step / axis.k) / 1000f * SoundBank.PER_SECOND).toInt()
                    var v = 0f; for (q in i..max(i, j)) if (q in wave.indices) v = max(v, wave[q])
                    val gone = t - c.from; val left = c.lasts - gone
                    val g = min(1f, min(if (c.fadeIn > 0f) gone / c.fadeIn else 1f, if (c.fadeOut > 0f) left / c.fadeOut else 1f)).coerceAtLeast(0f) * min(1f, c.volume)
                    val hh = max(1.dp.toPx(), v * g * (bar / 2f - 3.dp.toPx()))
                    drawLine(ink, Offset(x, mid - hh), Offset(x, mid + hh), w, androidx.compose.ui.graphics.StrokeCap.Round)
                    x += step
                }
            }
            if (picked) {
                drawRoundRect(colors.primary, o, z, r, style = Stroke(2.dp.toPx()))
                if (z.width > 28.dp.toPx()) for (x in listOf(x0 + 6.dp.toPx(), x1 - 6.dp.toPx())) drawRoundRect(colors.primary, Offset(x - 1.5.dp.toPx(), top + bar * 0.25f), Size(3.dp.toPx(), bar * 0.5f), CornerRadius(1.5.dp.toPx()))
            }
        }
        if (end < size.width) drawRect(colors.onSurface.copy(alpha = 0.06f), Offset(end, 0f), Size(size.width - end, size.height))
    }
}

/** What can be set of a sound. */
@Composable
internal fun SoundSettings(state: EditorState, c: SoundClip, title: Boolean) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    fun set(key: String, f: (SoundClip) -> SoundClip) = desk.editSound(c.id, "motion-sound-$key", f)
    fun sec(v: Float) = (v / 10f).roundToInt() / 100f
    val s = tr("s", "с")
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        if (title) Text(c.name.ifEmpty { tr("Sound", "Звук") }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        SetRow(tr("Volume", "Громкость")) {
            Slider(c.volume.coerceIn(0f, 1.5f), { v -> set("volume") { it.copy(volume = (v * 100f).roundToInt() / 100f) } }, Modifier.weight(1f), valueRange = 0f..1.5f)
            Text("${(c.volume * 100f).roundToInt()}%", Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1)
        }
        SetRow(tr("Starts · lasts", "Начало · длится")) {
            NumberField("", sec(c.at), { v -> set("at") { it.copy(at = max(0f, v * 1000f)) } }, Modifier.weight(1f), min = 0f, step = 0.05f, suffix = s)
            NumberField("", sec(c.lasts), { v -> set("lasts") { it.copy(to = min(it.length, it.from + max(50f, v * 1000f))) } }, Modifier.weight(1f), min = 0.05f, step = 0.05f, suffix = s)
        }
        SetRow(tr("From the file’s", "С какого места")) { NumberField("", sec(c.from), { v -> set("from") { val l = it.lasts; val f = (v * 1000f).coerceIn(0f, max(0f, it.length - 50f)); it.copy(from = f, to = min(it.length, f + l)) } }, Modifier.weight(1f), min = 0f, step = 0.1f, suffix = s) }
        SetRow(tr("Fades in · out", "Плавно вход · конец")) {
            NumberField("", sec(c.fadeIn), { v -> set("in") { it.copy(fadeIn = (v * 1000f).coerceIn(0f, it.lasts)) } }, Modifier.weight(1f), min = 0f, step = 0.1f, suffix = s)
            NumberField("", sec(c.fadeOut), { v -> set("out") { it.copy(fadeOut = (v * 1000f).coerceIn(0f, it.lasts)) } }, Modifier.weight(1f), min = 0f, step = 0.1f, suffix = s)
        }
        SetRow(tr("Is heard", "Слышен")) { Spacer(Modifier.weight(1f)); AppSwitch(!c.off, { on -> desk.editSound(c.id) { it.copy(off = !on) } }) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton({ Haptics.play(Haptic.CLICK); desk.setLine { it.copy(length = (c.at + c.lasts).coerceAtLeast(100f)) } }, Modifier.weight(1f).height(40.dp)) { Text(tr("Fit the timeline to it", "Таймлайн по звуку"), maxLines = 1) }
            TipIconButton(Icons.Outlined.Delete, tr("Delete", "Удалить"), { desk.removeSound(c.id) }, tint = colors.error)
        }
    }
}
