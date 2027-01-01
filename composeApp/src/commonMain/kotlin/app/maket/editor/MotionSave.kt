// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.MotionLoop
import app.maket.model.Timeline
import app.maket.platform.appDataDir
import app.maket.platform.canFilm
import app.maket.platform.deleteFile
import app.maket.platform.fileSize
import app.maket.platform.ioDispatcher
import app.maket.platform.keepFile
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.AnimatedDialog
import app.maket.ui.components.AppSwitch
import app.maket.ui.components.Busy
import app.maket.ui.components.ConnectedToggle
import app.maket.ui.components.FloatingSheet
import app.maket.ui.components.ProgressBar
import app.maket.ui.components.SheetTitle
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.sheetWindow
import app.maket.ui.components.verticalScroll
import app.maket.ui.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/** Saving what the timeline makes: what is wanted, and how far it is. Goes on when its card is closed. */
class FilmDesk(private val state: EditorState) {
    class Done(val kind: FilmKind, val name: String, val where: String, val bytes: Long)

    var open by mutableStateOf(false)
    var wish by mutableStateOf(FilmWish(if (canFilm) FilmKind.MP4 else FilmKind.GIF, if (canFilm) 1080 else 480, if (canFilm) 30 else 25))
    var progress by mutableStateOf<FilmProgress?>(null); private set
    var done by mutableStateOf<Done?>(null)
    var failed by mutableStateOf(false)
    private var job: Job? = null
    val busy: Boolean get() = progress != null

    fun stop() { job?.cancel(); job = null; progress = null }

    fun start(scope: CoroutineScope) {
        val desk = state.motion; val root = desk.root ?: return
        desk.stop(); state.finishTextEditing()
        done = null; failed = false; progress = FilmProgress(0, 1, null, null)
        val w = wish; val doc = state.document; val page = state.page; val at = desk.time
        fun clean(s: String) = s.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim()
        val name = clean(root.name).ifEmpty { clean(doc.name) }.ifEmpty { "noderaft" } + "." + w.kind.ext
        job = scope.launch {
            val path = appDataDir() + "/film/now." + w.kind.ext
            var ok: Done? = null
            try {
                val sound = if (w.kind == FilmKind.MP4 && w.sound) withContext(kotlinx.coroutines.Dispatchers.Default) { filmSound(w, page.nodes, root.id) } else null
                if (makeFilm(w, doc, page.nodes, root.id, path, Color(page.background), sound, at) { p -> if (progress != null) progress = p }) {
                    val size = fileSize(path)
                    val where = withContext(ioDispatcher) { keepFile(path, name, w.kind.mime) }
                    if (where != null) ok = Done(w.kind, name, where, size)
                }
                failed = ok == null; done = ok
                Haptics.play(if (ok != null) Haptic.CONFIRM else Haptic.REJECT)
                // (the card was closed meanwhile)
                if (!open) { if (ok != null) state.notice = Notice(tr("Saved · ", "Сохранено · ") + name, ok.where, openable = true) else state.toast(sorry) ; done = null }
            } finally { progress = null; job = null; deleteFile(path) }
        }
    }

    internal val sorry: String get() = tr("It couldn’t be saved. Try a smaller size", "Не получилось сохранить. Попробуйте размер поменьше")
}

internal fun sizeWords(b: Long): String = when {
    b < 1_000_000L -> tr("${max1(b / 1000)} KB", "${max1(b / 1000)} КБ")
    else -> ((b / 100_000L) / 10f).let { v -> val s = if (v >= 20f) "${v.roundToInt()}" else if (v % 1f == 0f) "${v.toInt()}" else "$v"; tr("$s MB", "${s.replace('.', ',')} МБ") }
}
private fun max1(v: Long) = if (v < 1) 1 else v

/** In the panel: one wide button. */
@Composable
fun MotionSave(state: EditorState) {
    val f = state.motion.film
    FilledTonalButton(
        { Haptics.play(Haptic.CLICK); f.open = true }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(if (app.maket.ui.theme.isExpressive) 48.dp else 40.dp),
    ) {
        if (f.busy) Busy(Modifier, 18.dp) else Icon(Icons.Outlined.FileDownload, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (f.busy) tr("Saving…", "Сохраняю…") else if (canFilm) tr("Save a video or a GIF", "Сохранить видео или GIF") else tr("Save a GIF", "Сохранить GIF"), maxLines = 1)
    }
}

/** On the strip: an icon, with a ring while something is being made. */
@Composable
fun MotionSaveButton(state: EditorState) {
    val f = state.motion.film; val colors = MaterialTheme.colorScheme
    Box(contentAlignment = Alignment.Center) {
        TipIconButton(Icons.Outlined.FileDownload, if (canFilm) tr("Save a video or a GIF", "Сохранить видео или GIF") else tr("Save a GIF", "Сохранить GIF"), { Haptics.play(Haptic.CLICK); f.open = true }, tint = if (f.busy) colors.primary else colors.onSurfaceVariant)
        f.progress?.let { p -> CircularProgressIndicator({ p.done / p.all.toFloat() }, Modifier.size(36.dp), strokeWidth = 2.dp, trackColor = colors.surfaceVariant) }
    }
}

/** The card itself: a sheet on a phone, a dialog on a computer. Stands with the editor's other sheets. */
@Composable
fun FilmCard(state: EditorState, compact: Boolean) {
    val scope = rememberCoroutineScope()
    val f = state.motion.film
    if (!f.open) return
    val close = { f.open = false; if (!f.busy) { f.done = null; f.failed = false } }
    if (state.motion.root == null) { close(); return }
    if (compact) FloatingSheet(close, halfFraction = 0.8f) {
        FilmTitle(state)
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f).sheetWindow(scroll).verticalScroll(scroll).navigationBarsPadding().padding(bottom = 16.dp)) { FilmBody(state, scope, close) }
    } else AnimatedDialog(close) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.widthIn(max = 440.dp)) {
            val scroll = rememberScrollState()
            Column(Modifier.padding(top = 24.dp)) { FilmTitle(state); Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(bottom = 16.dp)) { FilmBody(state, scope, close) } }
        }
    }
}

@Composable
private fun FilmTitle(state: EditorState) {
    val f = state.motion.film
    SheetTitle(if (f.busy) tr("Saving", "Сохраняю") else if (f.done != null) tr("Done", "Готово") else tr("Save", "Сохранить"), line = state.motion.root?.name)
}

private enum class Stand { ASK, MAKE, DONE }

@Composable
private fun ColumnScope.FilmBody(state: EditorState, scope: CoroutineScope, close: () -> Unit) {
    val f = state.motion.film
    AnimatedContent(
        if (f.busy) Stand.MAKE else if (f.done != null) Stand.DONE else Stand.ASK, Modifier.fillMaxWidth(),
        transitionSpec = { fadeIn(Motion.effects()).togetherWith(fadeOut(Motion.fastEffects())).using(SizeTransform(clip = false) { _, _ -> Motion.intSizeSmooth }) }, label = "film",
    ) { s ->
        when (s) {
            Stand.ASK -> FilmAsk(state) { f.start(scope) }
            Stand.MAKE -> FilmMake(state)
            Stand.DONE -> FilmDone(state, close)
        }
    }
}

@Composable
private fun Ask(title: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.height(8.dp)); content()
}

@Composable
private fun FilmAsk(state: EditorState, go: () -> Unit) {
    val f = state.motion.film; val w = f.wish; val colors = MaterialTheme.colorScheme
    val root = state.motion.root ?: return; val line = root.timeline ?: Timeline()
    Column(Modifier.fillMaxWidth()) {
        val kinds = listOfNotNull(FilmKind.MP4.takeIf { canFilm }, FilmKind.GIF, FilmKind.PNG)
        Box(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            ConnectedToggle(
                kinds.map { when (it) { FilmKind.MP4 -> tr("Video", "Видео"); FilmKind.GIF -> "GIF"; FilmKind.PNG -> tr("This frame", "Кадр") } }, kinds.indexOf(w.kind),
                { i -> val k = kinds[i]; if (k != w.kind) f.wish = w.copy(kind = k, short = when (k) { FilmKind.MP4 -> 1080; FilmKind.GIF -> 480; FilmKind.PNG -> 1080 }, fps = if (k == FilmKind.GIF) 25 else 30) },
                icons = kinds.map { when (it) { FilmKind.MP4 -> Icons.Outlined.Movie; FilmKind.GIF -> Icons.Outlined.Animation; FilmKind.PNG -> Icons.Outlined.Image } }, height = 48.dp,
            )
        }
        val shorts = (if (w.kind == FilmKind.GIF) listOf(240, 360, 480, 720) else listOf(720, 1080, 1440, 2160)).filter { s -> w.copy(short = s).size(root.w, root.h).let { min(it.first, it.second) } >= s * 0.97f || s == (if (w.kind == FilmKind.GIF) 240 else 720) }
        Ask(tr("Size", "Размер")) {
            val all = shorts + 0
            ConnectedToggle(all.map { if (it == 0) tr("As is", "Как есть") else if (it == 2160) "4K" else "$it" }, all.indexOf(w.short).let { if (it < 0) 0 else it }, { i -> f.wish = w.copy(short = all[i]) }, height = 40.dp)
        }
        if (w.kind != FilmKind.PNG) Ask(tr("Frames a second", "Кадров в секунду")) {
            val rates = if (w.kind == FilmKind.GIF) listOf(12, 20, 25, 50) else listOf(24, 30, 60)
            ConnectedToggle(rates.map { "$it" }, rates.indexOf(w.fps).coerceAtLeast(0), { i -> f.wish = w.copy(fps = rates[i]) }, height = 40.dp)
        }
        if (w.kind == FilmKind.MP4) Ask(tr("How many times it plays", "Сколько раз проиграть")) {
            val times = listOf(1, 2, 3, 5, 10)
            ConnectedToggle(times.map { "$it" }, times.indexOf(w.rounds).coerceAtLeast(0), { i -> f.wish = w.copy(rounds = times[i]) }, height = 40.dp)
        }
        if (w.kind == FilmKind.GIF) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Plays round and round", "Играет по кругу"), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
            AppSwitch(w.forEver, { on -> f.wish = w.copy(forEver = on) })
        }
        if (w.kind == FilmKind.MP4 && hasSound(state.page.nodes, root.id)) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("With sound", "Со звуком"), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
            AppSwitch(w.sound, { on -> f.wish = w.copy(sound = on) })
        }
        val (pw, ph) = w.size(root.w, root.h)
        val secs = ((w.lasts(line) / 100f).roundToInt() / 10f).let { if (it % 1f == 0f) "${it.toInt()}" else "$it" }
        Text(
            "$pw × $ph" + if (w.kind == FilmKind.PNG) tr(" · the moment the playhead is at", " · момент под ползунком") else tr(" · $secs s", " · ${secs.replace('.', ',')} с"),
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        if (f.failed) Text(f.sorry, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = colors.error, textAlign = TextAlign.Center)
        Button({ Haptics.play(Haptic.CLICK); go() }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).height(if (app.maket.ui.theme.isExpressive) 56.dp else 48.dp)) {
            Icon(Icons.Outlined.FileDownload, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
            Text(when (w.kind) { FilmKind.MP4 -> tr("Save the video", "Сохранить видео"); FilmKind.GIF -> tr("Save the GIF", "Сохранить GIF"); FilmKind.PNG -> tr("Save the frame", "Сохранить кадр") }, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun FilmMake(state: EditorState) {
    val f = state.motion.film; val colors = MaterialTheme.colorScheme; val p = f.progress ?: return
    val root = state.motion.root
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(16.dp)
        val k = if (root != null) (root.w / root.h.coerceAtLeast(1f)).coerceIn(0.3f, 4f) else 1f
        Box(Modifier.padding(vertical = 8.dp).heightIn(max = 260.dp).aspectRatio(k, matchHeightConstraintsFirst = k < 1.4f).clip(shape).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            p.picture?.let { Image(it, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) } ?: Busy(Modifier, 32.dp)
        }
        Spacer(Modifier.height(12.dp))
        ProgressBar(p.done / p.all.toFloat(), Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Frame ${p.done} of ${p.all}", "Кадр ${p.done} из ${p.all}") + (p.left?.let { s -> if (s >= 90) tr(" · ${(s + 30) / 60} min left", " · ещё ${(s + 30) / 60} мин") else tr(" · $s s left", " · ещё $s с") } ?: ""),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton({ Haptics.play(Haptic.CLICK); f.stop() }, Modifier.fillMaxWidth().height(48.dp)) { Text(tr("Cancel", "Отмена")) }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FilmDone(state: EditorState, close: () -> Unit) {
    val f = state.motion.film; val colors = MaterialTheme.colorScheme; val d = f.done ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(vertical = 12.dp).size(64.dp).clip(RoundedCornerShape(50)).background(colors.primaryContainer), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Check, null, Modifier.size(32.dp), tint = colors.onPrimaryContainer) }
        Text(d.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(d.where + " · " + sizeWords(d.bytes), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val h = if (app.maket.ui.theme.isExpressive) 56.dp else 48.dp
            FilledTonalButton({ Haptics.play(Haptic.CLICK); if (!app.maket.platform.openLastExport()) state.toast(tr("Couldn’t open", "Не удалось открыть")) }, Modifier.weight(1f).height(h)) { Text(if (app.maket.platform.isDesktopPlatform) tr("Show", "Показать") else tr("Open", "Открыть"), maxLines = 1) }
            if (app.maket.platform.canShare) Button({ Haptics.play(Haptic.CLICK); app.maket.platform.shareLastExport() }, Modifier.weight(1f).height(h)) { Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Share", "Поделиться"), maxLines = 1) }
            else Button({ Haptics.play(Haptic.CLICK); close() }, Modifier.weight(1f).height(h)) { Text(tr("Done", "Готово"), maxLines = 1) }
        }
        Spacer(Modifier.height(8.dp))
    }
}
