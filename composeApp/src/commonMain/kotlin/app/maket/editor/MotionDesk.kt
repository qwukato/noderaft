// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import app.maket.model.ClipBy
import app.maket.model.ClipPhase
import app.maket.model.Ease
import app.maket.model.Key
import app.maket.model.MotionClip
import app.maket.model.MotionLoop
import app.maket.model.Node
import app.maket.model.NodeMotion
import app.maket.model.NodeType
import app.maket.model.Timeline
import app.maket.model.Track
import app.maket.model.Val
import app.maket.model.ancestors
import app.maket.model.descendantIds
import app.maket.model.moves
import app.maket.model.newId
import app.maket.model.ownsTime
import app.maket.model.place
import app.maket.model.timeOf
import app.maket.motion.Look
import app.maket.motion.Looks
import app.maket.motion.MProps
import app.maket.motion.Moment
import app.maket.motion.MotionScene
import app.maket.motion.SAME
import app.maket.motion.keyAt
import app.maket.motion.keyed
import app.maket.motion.ofText
import app.maket.motion.track
import app.maket.motion.tracks
import app.maket.motion.unposed
import app.maket.motion.valueAt
import app.maket.motion.with
import app.maket.motion.withClips
import app.maket.motion.withTracks
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One key on the timeline. */
data class KeyRef(val node: String, val prop: String, val t: Float)

/** A ready-made animation on the timeline. */
data class ClipRef(val node: String, val clip: String)

/**
 * What the motion panel shows: the layers over time, one layer's properties, ready-made animations, how a key is come to, the
 * timeline itself; on the phone also what can be added to a layer, and one thing it does from its beginning to its end.
 */
enum class MotionPane { TIME, LOOKS, LAYER, ADD, ACTION, EASE, SETUP }

/** The pages one goes between; the others are gone into from them, and back out of. */
internal val TABS = listOf(MotionPane.TIME, MotionPane.LOOKS, MotionPane.LAYER)

/**
 * The Motion mode of the editor: which timeline is open, where it stands, and everything done to keys. What is on the canvas is
 * the page at that moment ([EditorState.nodes]); the design itself stays in the document.
 */
class MotionDesk(private val state: EditorState) {
    var on by mutableStateOf(false)
        private set

    /** The frame (or component) whose timeline is open. */
    var rootId by mutableStateOf<String?>(null)
        private set

    /** Where the timeline stands, ms. */
    var time by mutableFloatStateOf(0f)
        private set

    /** What is changed makes keys; otherwise only what has keys already gets another, and the rest changes the design. */
    var recording by mutableStateOf(true)
    var playing by mutableStateOf(false)
        private set

    /** Where it stands while it plays (apart from [time], so that only the canvas and the playhead follow it). */
    var playTime by mutableFloatStateOf(0f)
        private set

    private var keysNow by mutableStateOf<Set<KeyRef>>(emptySet())
    private var clipNow by mutableStateOf<ClipRef?>(null)
    // (one thing is picked at a time: keys, an animation or a sound)
    var keys: Set<KeyRef> get() = keysNow; set(v) { keysNow = v; if (v.isNotEmpty()) sound = null }
    var clip: ClipRef? get() = clipNow; set(v) { clipNow = v; if (v != null) sound = null }
    var pane by mutableStateOf(MotionPane.TIME)

    /** Saving it as a film. */
    val film = FilmDesk(state)

    /** The side panel (computer) is about the motion, not about the design. */
    var side by mutableStateOf(true)

    /** The curve the last keys were given: new ones start with it. */
    var ease by mutableStateOf(Ease())

    /** Layers whose properties are folded out on the timeline. */
    var open by mutableStateOf<Set<String>>(emptySet())

    /** Pixels (dp) to a millisecond, and what of the timeline is at the left edge, ms. */
    var zoom by mutableFloatStateOf(0f)
    var left by mutableFloatStateOf(0f)

    /** How much of the canvas the panel covers (phone), px; how tall and wide the strip is (computer), dp. */
    var height by mutableFloatStateOf(0f)
    var stripHeight = STRIP
    internal var stripWidth = 800f

    fun zoomStep(f: Float) {
        val l = line.length.coerceAtLeast(1f); val room = (stripWidth - 236f).coerceAtLeast(100f); val fit = room / l
        val was = if (zoom <= 0f) fit else zoom
        val now = (was * f).coerceIn(fit, 4f)
        // (the playhead stays in the middle of it)
        zoom = if (now <= fit * 1.001f) 0f else now
        left = (head - room / now / 2f).coerceIn(0f, max(0f, l - room / now))
    }

    internal val scene by derivedStateOf(referentialEqualityPolicy()) { MotionScene(state.page.nodes, state::fitTexts) }

    /** The page at [time]. */
    internal val moment: Moment? by derivedStateOf(referentialEqualityPolicy()) { rootId?.takeIf { on }?.let { scene.at(it, time) } }

    /** The page as it plays. */
    internal val playingNodes: List<Node>? by derivedStateOf(referentialEqualityPolicy()) { rootId?.takeIf { on && playing }?.let { scene.at(it, playTime).nodes } }

    val root: Node? get() = rootId?.let { id -> state.page.nodes.firstOrNull { it.id == id } }
    val line: Timeline get() = root?.timeline ?: Timeline()

    /** Where the playhead is seen. */
    val head: Float get() = if (playing) playTime else time

    // ------------------------------------------------------------------ in and out

    fun enter(): Boolean {
        val map = state.restMap
        val sel = state.selection.firstNotNullOfOrNull { map.timeOf(it) }
        val root = sel ?: rootId?.takeIf { map[it]?.ownsTime() == true } ?: nearest()
        if (root == null) { state.toast(tr("Motion works inside a frame: put the layers in one first", "Моушен работает внутри фрейма: сначала поместите слои во фрейм")); return false }
        state.finishTextEditing(); state.setPrototypeMode(false)
        state.tool = Tool.SELECT; state.dockOpen = false; state.libraryOpen = false; side = true
        if (rootId != root) { rootId = root; time = 0f; zoom = 0f; left = 0f }
        keys = emptySet(); clip = null; playing = false; back = null; until = -1f; act = null; pane = MotionPane.TIME
        on = true
        if (open.isEmpty()) open = state.selection
        Haptics.play(Haptic.CONFIRM)
        return true
    }

    fun leave() { if (!on) return; playing = false; back = null; until = -1f; on = false; keys = emptySet(); clip = null; act = null }

    fun toggle() { if (on) leave() else enter() }

    /** The screen nearest to the middle of the view. */
    private fun nearest(): String? {
        val c = state.toWorld(state.canvasCenter())
        return state.restTree[null].orEmpty().filter { it.type == NodeType.FRAME && it.visible && it.mockOf == null }.minByOrNull { f ->
            val dx = max(0f, max(f.x - c.x, c.x - f.x - f.w)); val dy = max(0f, max(f.y - c.y, c.y - f.y - f.h)); dx * dx + dy * dy
        }?.id
    }

    /** Another layer was picked: the timeline it is on opens. */
    fun follow() {
        if (!on) return
        val map = state.restMap
        if (rootId !in map) { val r = nearest(); if (r == null) leave() else { rootId = r; seek(0f) } }
        val ids = state.selection
        keys = keys.filterTo(HashSet()) { it.node in ids }; if (clip?.node !in ids) clip = null
        val to = ids.firstNotNullOfOrNull { map.timeOf(it) }
        if (to == null) { keepAct(); return }
        if (to != rootId) { stop(); rootId = to; time = time.coerceAtMost(line.length); left = 0f; zoom = 0f }
        if (ids.size == 1 && ids.first() != rootId) open = ids
        keepAct()
    }

    /** What was being set up of one layer goes on with the next, if that does the same. */
    private fun keepAct() {
        val p = act ?: return
        if (actKeys.isEmpty()) { act = null; if (pane == MotionPane.ACTION || pane == MotionPane.EASE) pane = if (state.selection.isEmpty()) MotionPane.TIME else MotionPane.LAYER }
        else if (pane == MotionPane.ACTION && keys.none { it.prop == p }) pickStep(actKeys.minBy { abs(it.t - time) }.t)
    }

    /** Goes into the timeline of a component inside, or back out. */
    fun openTimeline(id: String) { stop(); rootId = id; time = 0f; zoom = 0f; left = 0f; keys = emptySet(); clip = null; act = null; if (pane !in TABS) pane = MotionPane.TIME; if (state.selection.any { state.restMap.timeOf(it) != id }) state.clearSelection() }

    /** The timeline around the open one. */
    val outer: String? get() = rootId?.let { id -> state.restMap[id]?.parentId?.let { state.restMap.timeOf(id) }?.takeIf { it != id } }

    // ------------------------------------------------------------------ time

    /** To the nearest step of the grid (or to a frame of the film). */
    fun snapped(t: Float, free: Boolean = false): Float {
        val l = line
        val v = t.coerceIn(0f, MAX)
        if (free) return v.roundToInt().toFloat()
        if (l.inFrames) { val f = 1000f / l.fps; return ((v / f).roundToInt() * f).let { (it * 100f).roundToInt() / 100f } }
        return if (l.grid > 0f) (v / l.grid).roundToInt() * l.grid else v.roundToInt().toFloat()
    }

    fun seek(t: Float) { if (playing) stop(); time = t.coerceIn(0f, max(line.length, 1f)) }

    fun play() {
        if (!on || rootId == null) return
        state.finishTextEditing()
        // (while one action is set up, it plays from where that begins, and the end being set is what stands there after)
        val a = if (pane == MotionPane.ACTION) actKeys.firstOrNull()?.t else null
        back = if (a != null) time else null; until = -1f
        playTime = a ?: if (time >= line.length - 1f) 0f else time
        from = playTime; gone = 0f; playing = true
        Haptics.play(Haptic.CLICK)
    }
    private var from = 0f
    private var gone = 0f

    /** Where the playhead goes back to when it stops, and where a short look at something ends. */
    private var back: Float? = null
    private var until = -1f

    /** What plays is only a short look at one thing. */
    internal val isPeek: Boolean get() = until >= 0f

    /** Shows what happens from [a] to [b] once, and is back where it was (or stands at [then]). */
    fun preview(a: Float, b: Float, then: Float? = null) {
        if (!on || rootId == null) return
        val was = then ?: if (playing) back ?: time else time
        stop(); back = was; until = b.coerceAtMost(line.length); playTime = a; from = a; gone = 0f; playing = true
    }

    fun stop() { if (!playing) return; playing = false; time = (back ?: playTime).coerceIn(0f, line.length); back = null; until = -1f }
    fun playOrStop() = if (playing) { stop(); Haptics.play(Haptic.CLICK) } else play()

    /** How long it has been playing, from the start of its time. */
    internal val sofar: Float get() = from + gone

    /** [dt] ms have gone by while playing; [ear]: where its sounds are, and what is seen goes by them. */
    internal fun tick(dt: Float, ear: Float? = null) {
        if (!playing) return
        gone += if (ear == null) dt else (dt + (ear - sofar).coerceIn(-150f, 150f) * 0.1f).coerceAtLeast(0f)
        val l = line
        if (until >= 0f && from + gone >= until) { stop(); return }
        if (l.loop == MotionLoop.ONCE && from + gone >= l.length) { playTime = l.length; stop(); return }
        playTime = l.place(from + gone)
    }

    /** One step of the grid on or back, or ten of them. */
    fun step(dir: Int, far: Boolean) { val l = line; seek(snapped(time + dir * (if (far) 10 else 1) * (if (l.inFrames) 1000f / l.fps else if (l.grid > 0f) l.grid else 10f))); Haptics.play(Haptic.TICK) }

    /** The key (or the edge of an animation) before or after the playhead. */
    fun jump(dir: Int) {
        val all = stops()
        val t = time
        val to = if (dir > 0) all.firstOrNull { it > t + SAME } ?: line.length else all.lastOrNull { it < t - SAME } ?: 0f
        seek(to); Haptics.play(Haptic.TICK)
    }

    /** Every moment something starts, ends or is told, of the picked layers, or of all. */
    fun stops(only: Set<String> = state.selection): List<Float> {
        val l = rows().filter { only.isEmpty() || it.id in only }.ifEmpty { rows() }
        return l.flatMap { n -> n.tracks.flatMap { tr -> tr.keys.map { it.t } } + n.motion?.clips.orEmpty().flatMap { listOf(it.start, it.start + it.length) } }.filter { it <= line.length + SAME }.distinctBy { (it / SAME).roundToInt() }.sorted()
    }

    // ------------------------------------------------------------------ videos

    /** The frame's videos: they go with its time, and stand where it stands. */
    internal fun films(): List<Node> {
        val id = rootId?.takeIf { on } ?: return emptyList(); val ids = state.page.nodes.descendantIds(id)
        return state.page.nodes.filter { it.video?.on == true && it.visible && it.id in ids }
    }

    private var late: kotlinx.coroutines.Job? = null

    internal fun showFilms(scope: kotlinx.coroutines.CoroutineScope, t: Float, going: Boolean) {
        val v = state.videos ?: return
        late?.cancel()
        for (n in films()) {
            val c = n.video ?: continue
            v.pause(n.id); v.seek(n.id, c.secondAt(t))
            if (!going || c.start > app.maket.model.VideoStart.DELAY) continue
            val wait = if (c.start == app.maket.model.VideoStart.DELAY) c.delay - t else 0f
            if (wait <= 0f) v.play(n.id) else late = scope.launch { kotlinx.coroutines.delay(wait.toLong()); if (playing) v.play(n.id) }
        }
    }

    // ------------------------------------------------------------------ sounds

    /** The picked sound. */
    var sound by mutableStateOf<String?>(null)
    val soundClip: app.maket.model.SoundClip? get() = sound?.let { id -> line.sounds.firstOrNull { it.id == id } }

    fun addSound(scope: kotlinx.coroutines.CoroutineScope) {
        if (rootId == null) return
        scope.launch {
            val file = arrayOf("")
            val got = app.maket.platform.pickSound { ext -> file[0] = app.maket.data.VideoStore.fresh(ext); app.maket.data.VideoStore.path(file[0]) } ?: return@launch
            val long = SoundBank.length(file[0])
            if (long < 30f) { app.maket.platform.deleteFile(got.path); state.toast(tr("Couldn’t read this sound", "Не удалось прочитать этот звук")); return@launch }
            val l = line; val at = if (time >= l.length - 50f) 0f else time
            val c = app.maket.model.SoundClip(newId(), file[0], got.name, long, at = at, to = kotlin.math.min(long, max(l.length - at, 200f)))
            setLine { it.copy(sounds = it.sounds + c) }
            pickSound(c.id); pane = MotionPane.TIME
            Haptics.play(Haptic.CONFIRM)
        }
    }

    fun pickSound(id: String?) { sound = id; if (id != null) { keys = emptySet(); clip = null } }
    fun editSound(id: String, key: String? = null, f: (app.maket.model.SoundClip) -> app.maket.model.SoundClip) = setLine(key) { l -> l.copy(sounds = l.sounds.map { if (it.id == id) f(it) else it }) }
    fun removeSound(id: String) { setLine { l -> l.copy(sounds = l.sounds.filter { it.id != id }) }; if (sound == id) sound = null; Haptics.play(Haptic.TICK) }

    // ------------------------------------------------------------------ what is on the timeline

    /** The layers with something on the open timeline, as the list of layers has them (the topmost first), and the picked ones. */
    fun rows(): List<Node> {
        val root = rootId ?: return emptyList()
        val tree = state.restTree
        val out = ArrayList<Node>()
        val sel = state.selection
        fun go(id: String) {
            for (n in tree[id].orEmpty().asReversed()) {
                if (n.moves || n.motion?.tracks?.isNotEmpty() == true || n.motion?.clips?.isNotEmpty() == true || n.id in sel || n.timeline != null && n.ownsTime()) out += n
                if (!n.ownsTime()) go(n.id)
            }
        }
        root().let { if (it != null && (it.tracks.isNotEmpty() || it.id in sel) && it.parentId == null) out += it }
        go(root)
        return out
    }
    private fun root() = root

    /** A layer's own time, when the timeline it is on stands at [t]: what is inside a component goes by the component's. */
    val isOpen: (String) -> Boolean get() = { state.restMap.timeOf(it) == rootId }

    // ------------------------------------------------------------------ changes

    /** A change to the layers themselves (their keys), one step of the history; [key]: goes on with the one before. */
    fun edit(ids: Collection<String>, key: String? = null, f: (Node) -> Node) {
        val set = ids.toSet()
        state.atRest {
            val list = state.page.nodes.map { if (it.id in set) f(it) else it }
            if (key == null) state.commit(list) else state.commitCoalesced(key, list)
        }
    }

    /** The same in the middle of a gesture: no step of its own. */
    internal fun editLive(ids: Collection<String>, f: (Node) -> Node) { val set = ids.toSet(); state.atRest { state.setNodes(state.page.nodes.map { if (it.id in set) f(it) else it }) } }

    /** [n] with [prop] being [v] at the playhead. */
    internal fun keyedNow(n: Node, prop: String, v: Val, was: Val): Node = n.keyed(prop, time, v, was, ease)

    fun setLine(key: String? = null, f: (Timeline) -> Timeline) { val id = rootId ?: return; edit(listOf(id), key) { it.copy(timeline = f(it.timeline ?: Timeline())) } }

    /** What a layer is at the playhead by its keys, or as designed. */
    fun value(n: Node, prop: String): Val? = n.valueAt(prop, head)

    /** The value as it is seen now: in the middle of an animation too. */
    fun hasKey(n: Node, prop: String): Boolean = n.track(prop)?.keyAt(time) != null

    /** The diamond beside a property: a key here with what it is now, or none. */
    fun toggleKey(ids: Collection<String>, prop: String) {
        val t = snapped(time, free = true).let { s -> if (abs(s - time) < SAME) s else time }
        val map = state.restMap
        val l = ids.mapNotNull { map[it] }.filter { it.valueAt(prop, t) != null }
        if (l.isEmpty()) return
        val all = l.all { hasKey(it, prop) }
        edit(l.map { it.id }) { n ->
            if (all) n.withTracks(n.tracks.map { tr -> if (tr.prop == prop) tr.copy(keys = tr.keys.filter { abs(it.t - t) >= SAME }) else tr })
            else if (hasKey(n, prop)) n
            else n.valueAt(prop, t)?.let { v -> n.track(prop)?.let { tr -> n.withTracks(n.tracks.map { if (it === tr) tr.with(t, v, ease) else it }) } ?: n.keyed(prop, t, v, null, ease) } ?: n
        }
        keys = if (all) emptySet() else l.mapTo(HashSet()) { KeyRef(it.id, prop, t) }
        clip = null
        Haptics.play(if (all) Haptic.TICK else Haptic.CONFIRM)
    }

    /** A value set by hand (a slider, a field): a key at the playhead, whether recording or not. */
    fun set(ids: Collection<String>, prop: String, key: String, f: (Val) -> Val) {
        val t = time
        edit(ids, key) { n -> n.valueAt(prop, t)?.let { v -> n.keyed(prop, t, f(v), v, ease) } ?: n }
        val now = state.restMap
        keys = ids.filter { now[it]?.track(prop)?.keyAt(t) != null }.mapTo(HashSet()) { KeyRef(it, prop, t) }
    }

    fun removeTrack(ids: Collection<String>, prop: String) { edit(ids) { n -> n.withTracks(n.tracks.filter { it.prop != prop }) }; keys = keys.filterTo(HashSet()) { it.prop != prop || it.node !in ids }; Haptics.play(Haptic.TICK) }
    fun mute(id: String, prop: String) = edit(listOf(id)) { n -> n.withTracks(n.tracks.map { if (it.prop == prop) it.copy(off = !it.off) else it }) }

    private fun Node.picked(tr: Track, k: Key) = KeyRef(id, tr.prop, k.t) in keys

    fun deleteKeys() {
        sound?.let { removeSound(it); return }
        val c = clip
        if (c != null) { removeClip(c); return }
        if (keys.isEmpty()) return
        edit(keys.map { it.node }) { n -> n.withTracks(n.tracks.map { tr -> tr.copy(keys = tr.keys.filter { !n.picked(tr, it) }) }) }
        keys = emptySet(); Haptics.play(Haptic.TICK)
    }

    fun setEase(e: Ease, key: String? = null) {
        ease = e
        val c = clip
        if (c != null) { editClip(c, key) { it.copy(ease = e) }; return }
        if (keys.isNotEmpty()) edit(keys.map { it.node }, key) { n -> n.withTracks(n.tracks.map { tr -> tr.copy(keys = tr.keys.map { if (n.picked(tr, it)) it.copy(ease = e) else it }) }) }
    }

    /** The curve of what is picked. */
    val pickedEase: Ease? get() {
        val map = state.restMap
        clip?.let { c -> return map[c.node]?.motion?.clips?.firstOrNull { it.id == c.clip }?.ease }
        return keys.firstNotNullOfOrNull { k -> map[k.node]?.track(k.prop)?.keyAt(k.t)?.ease }
    }

    // ------------------------------------------------------------------ dragging on the timeline

    /** The layers as they were when the drag began: every step of it starts from there. */
    private var held: Map<String, Node> = emptyMap()
    private var heldKeys: Set<KeyRef> = emptySet()

    fun hold(ids: Collection<String>) { held = state.restMap.let { m -> ids.mapNotNull { m[it] }.associateBy { it.id } }; heldKeys = keys }

    /** The picked keys [by] ms later than they were when taken; together, and never before the start. */
    fun moveKeys(by: Float, copies: Boolean = false) {
        if (heldKeys.isEmpty()) return
        val d = max(by, -heldKeys.minOf { it.t })
        edit(held.keys, "motion-keys") { n -> val o = held.getValue(n.id); n.withTracks(o.tracks.map { tr -> tr.shifted(o.id, d, heldKeys, copies) }) }
        keys = heldKeys.mapTo(HashSet()) { it.copy(t = it.t + d) }
    }

    private fun Track.shifted(id: String, d: Float, which: Set<KeyRef>, copies: Boolean): Track {
        val (mine, rest) = keys.partition { KeyRef(id, prop, it.t) in which }
        if (mine.isEmpty()) return this
        val moved = mine.map { it.copy(t = it.t + d) }
        return copy(keys = ((if (copies) keys else rest).filter { k -> moved.none { abs(it.t - k.t) < SAME } } + moved).sortedBy { it.t })
    }

    /** All a layer does, [by] ms later. */
    fun moveLayer(ids: Collection<String>, by: Float) {
        val first = held.values.mapNotNull { it.span()?.first }.minOrNull() ?: return
        val d = max(by, -first)
        edit(ids.filter { it in held }, "motion-layer") { n -> held.getValue(n.id).let { o -> n.withTimes(o) { it + d } } }
        keys = emptySet()
    }

    /** What a layer does takes the time from [a] to [b]: everything in it closer together or further apart. */
    fun stretchLayer(id: String, a: Float, b: Float) {
        val o = held[id] ?: return; val (x, y) = o.span() ?: return
        if (b - a < 10f || y - x < 1f) return
        val k = (b - a) / (y - x)
        edit(listOf(id), "motion-layer") { n -> n.withTimes(o, k) { (a + (it - x) * k).coerceAtLeast(0f) } }
        keys = emptySet()
    }

    private fun Node.withTimes(o: Node, k: Float = 1f, f: (Float) -> Float): Node =
        withTracks(o.tracks.map { tr -> tr.copy(keys = tr.keys.map { it.copy(t = f(it.t)) }) }).let { n ->
            val c = o.motion?.clips.orEmpty(); if (c.isEmpty()) n else n.withClips(c.map { it.copy(start = f(it.start), length = it.length * k) })
        }

    // ------------------------------------------------------------------ ready-made animations

    fun clipOf(r: ClipRef?): MotionClip? = r?.let { c -> state.restMap[c.node]?.motion?.clips?.firstOrNull { it.id == c.clip } }

    /** Which of them are looked through: those that come in, that go on, or that go out. */
    var lookPhase by mutableStateOf(ClipPhase.IN)

    /** The layers a ready-made animation can go to now: the picked ones on this timeline. */
    fun targets(): List<Node> { val map = state.restMap; return state.selection.mapNotNull { map[it] }.filter { it.parentId != null && map.timeOf(it.id) == rootId } }

    /** Puts [look] on the picked layers: coming in from the start of the time or from the playhead, going out to the end. */
    fun addClip(look: Look, phase: ClipPhase) {
        val to = targets(); val l = line
        if (to.isEmpty()) { state.toast(tr("Pick a layer in the frame first", "Сначала выберите слой во фрейме")); return }
        var last: ClipRef? = null
        edit(to.map { it.id }) { n ->
            val same = n.motion?.clips.orEmpty().filter { it.phase == phase }
            val at = when (phase) {
                ClipPhase.IN -> if (time >= l.length - 50f) 0f else time
                ClipPhase.OUT -> if (time > SAME && time < l.length - 50f) time else max(0f, l.length - look.length)
                ClipPhase.LOOP -> if (time >= l.length - 50f) 0f else time
            }
            var c = look.clip(phase, snapped(at, free = true), n)
            if (phase == ClipPhase.LOOP) { val whole = max(look.length, l.length - c.start); c = c.copy(length = whole, times = (whole / look.length).roundToInt().coerceAtLeast(1)) }
            else if (c.start + c.length > l.length && c.start < l.length) c = c.copy(length = max(100f, l.length - c.start))
            // Tried one after another, a look takes the place of the one before it
            val old = same.firstOrNull { it.id == clip?.clip && clip?.node == n.id } ?: same.firstOrNull { abs(it.start - c.start) < SAME }
            if (old != null) c = c.copy(id = old.id, start = old.start, length = if (phase == ClipPhase.LOOP) old.length else c.length)
            last = ClipRef(n.id, c.id)
            n.withClips(n.motion?.clips.orEmpty().let { all -> if (old != null) all.map { if (it.id == old.id) c else it } else all + c })
        }
        clip = last; keys = emptySet()
        Haptics.play(Haptic.CONFIRM)
    }

    fun editClip(r: ClipRef, key: String? = null, f: (MotionClip) -> MotionClip) = edit(listOf(r.node), key) { n -> n.withClips(n.motion?.clips.orEmpty().map { if (it.id == r.clip) f(it) else it }) }
    fun removeClip(r: ClipRef) { edit(listOf(r.node)) { n -> n.withClips(n.motion?.clips.orEmpty().filter { it.id != r.clip }) }; if (clip == r) clip = null; Haptics.play(Haptic.TICK) }

    /** All motion of the picked layers away. */
    fun clear(ids: Collection<String>) { edit(ids) { n -> if (n.parentId == null) n.withTracks(emptyList()) else n.copy(motion = null) }; keys = emptySet(); clip = null; Haptics.play(Haptic.TICK) }

    // ------------------------------------------------------------------ copied motion

    /** Keys copied from the timeline, counted from the first of them; or a layer's whole motion. */
    private var copiedKeys: List<Pair<String, Key>> = emptyList()
    private var copiedMotion: NodeMotion? = null
    val canPaste: Boolean get() = copiedKeys.isNotEmpty() || copiedMotion != null

    fun copy() {
        val map = state.restMap
        if (keys.isNotEmpty()) {
            val a = keys.minOf { it.t }
            copiedKeys = keys.mapNotNull { k -> map[k.node]?.track(k.prop)?.keyAt(k.t)?.let { k.prop to it.copy(t = it.t - a) } }; copiedMotion = null
        } else {
            copiedMotion = clip?.let { c -> clipOf(c)?.let { NodeMotion(clips = listOf(it)) } } ?: targets().firstOrNull()?.motion ?: return
            copiedKeys = emptyList()
        }
        Haptics.play(Haptic.CONFIRM); state.toast(tr("Motion copied", "Анимация скопирована"))
    }

    /** At the playhead, onto the picked layers. */
    fun paste() {
        val to = targets().ifEmpty { return }
        val t = time
        val m = copiedMotion
        if (m != null) edit(to.map { it.id }) { n ->
            val one = m.tracks.isEmpty()
            if (one) n.withClips(n.motion?.clips.orEmpty() + m.clips.map { it.copy(id = newId(), start = t, by = if (it.by.ofText() && n.type != NodeType.TEXT) ClipBy.LAYER else it.by) })
            else n.copy(motion = m.copy(tracks = m.tracks.filter { it.prop in MProps.idsFor(n) && MProps.of(it.prop)?.get?.invoke(n)?.let { v -> it.keys.all { k -> k.at.alike(v) } } == true }, clips = m.clips.map { it.copy(id = newId(), by = if (it.by.ofText() && n.type != NodeType.TEXT) ClipBy.LAYER else it.by) }))
        } else {
            edit(to.map { it.id }) { n ->
                copiedKeys.groupBy { it.first }.entries.fold(n) { a, (prop, ks) ->
                    if (prop !in MProps.idsFor(a) || MProps.of(prop)?.get?.invoke(a)?.alike(ks[0].second.at) != true) a
                    else a.withTracks((a.track(prop) ?: Track(prop, emptyList())).let { tr -> val put = ks.map { it.second.copy(t = it.second.t + t) }; a.tracks.filter { it.prop != prop } + tr.copy(keys = (tr.keys.filter { k -> put.none { abs(it.t - k.t) < SAME } } + put).sortedBy { it.t }) })
                }
            }
            keys = to.flatMapTo(HashSet()) { n -> copiedKeys.map { KeyRef(n.id, it.first, it.second.t + t) } }.filterTo(HashSet()) { k -> state.restMap[k.node]?.track(k.prop)?.keyAt(k.t) != null }
        }
        Haptics.play(Haptic.CONFIRM)
    }

    private fun Val.alike(o: Val) = v.size == o.v.size && c.size == o.c.size && (s == null) == (o.s == null)

    // ------------------------------------------------------------------ the page at a moment, and back

    /** What a change to the page as it is seen means for the page itself. */
    internal fun unpose(list: List<Node>): List<Node> {
        val m = moment ?: return list
        val root = rootId ?: return list
        val base = state.page.nodes
        if (list === m.nodes) return base
        val out = unposed(base, m, list, { it.clocks(root, time) }, recording && !playing, ease, state.selection) { MotionScene(it, state::fitTexts) }
        return bothEnds(base, out)
    }

    // ------------------------------------------------------------------ one action: a property from its beginning to its end

    /** The action being set up (phone): a property of the picked layers. */
    var act by mutableStateOf<String?>(null)
        private set
    private var cameFrom = MotionPane.TIME

    /** Who an action goes to: the picked layers on this timeline, or the frame itself when it is the one picked. */
    fun actors(): List<Node> {
        val r = rootId?.takeIf { it in state.selection }?.let { state.restMap[it] }
        return if (r != null && r.parentId == null) listOf(r) else targets()
    }

    /** What is being set up as the first of the picked layers has it: its steps. */
    val actKeys: List<Key> get() = act?.let { p -> actors().firstOrNull()?.track(p)?.keys }.orEmpty()

    /** Goes into a page that is come back from. */
    fun goInto(p: MotionPane) { if (pane in TABS) cameFrom = pane; pane = p }

    /** One step back out: true if there was something to leave. */
    fun goBack(): Boolean {
        when {
            pane == MotionPane.EASE && act != null -> { pane = MotionPane.ACTION; actKeys.minByOrNull { abs(it.t - time) }?.let { pickStep(it.t) } }
            pane == MotionPane.ACTION -> dropAct(cameFrom)
            pane !in TABS -> pane = cameFrom
            keys.isNotEmpty() || clip != null || sound != null -> { if (sound != null && pane == MotionPane.LAYER) pane = MotionPane.TIME; keys = emptySet(); clip = null; sound = null }
            else -> return false
        }
        return true
    }

    /** No action is set up any more. */
    fun dropAct(to: MotionPane = MotionPane.LAYER) { stop(); act = null; keys = emptySet(); if (pane == MotionPane.ACTION || pane == MotionPane.EASE) pane = to }

    /** Another page chosen below. */
    fun goTo(p: MotionPane) { if (act != null) { stop(); act = null; keys = emptySet() }; pane = p }

    /**
     * Opens [prop] of the picked layers to be set up, at the step nearest to [at]. What they don't do yet they begin to: from the
     * playhead on, a second long, the same at both ends until one of them is changed.
     */
    fun openAct(prop: String, at: Float? = null) {
        stop()
        val to = actors().ifEmpty { return }
        if (to.first().track(prop)?.keys.isNullOrEmpty()) {
            val l = line
            val a = if (time >= l.length - 200f) 0f else snapped(time); val b = min(a + 1000f, max(l.length, a + 200f))
            edit(to.map { it.id }) { n -> if (n.track(prop)?.keys?.isNotEmpty() == true) n else n.valueAt(prop, a)?.let { v -> n.withTracks(n.tracks.filter { it.prop != prop } + Track(prop, listOf(Key(a, v, ease), Key(b, v, ease)))) } ?: n }
            Haptics.play(Haptic.CONFIRM)
        } else Haptics.play(Haptic.CLICK)
        clip = null; sound = null
        goInto(MotionPane.ACTION); act = prop
        actKeys.let { ks -> (if (at == null) ks.firstOrNull() else ks.minByOrNull { abs(it.t - at) })?.let { pickStep(it.t) } }
    }

    /** One of the steps in hand: the playhead stands there, and what is changed is what the layer is at it. */
    fun pickStep(t: Float) {
        val p = act ?: return
        seek(t); clip = null
        keys = actors().mapNotNullTo(HashSet()) { n -> n.track(p)?.keyAt(t)?.let { KeyRef(n.id, p, it.t) } }
    }

    /** One more step: where the playhead is if that is apart from the others, or after the last of them (the time gets longer for it). */
    fun addStep() {
        val p = act ?: return; val ks = actKeys.ifEmpty { return }; val l = line
        val gap = if (ks.size > 1) ks.last().t - ks[ks.size - 2].t else 1000f
        val t = if (ks.none { abs(it.t - time) < 40f }) time else (ks.last().t + gap).coerceAtMost(MAX)
        val ids = actors().mapTo(HashSet()) { it.id }
        edit(ids + listOfNotNull(rootId)) { n ->
            val m = if (n.id in ids) n.valueAt(p, t)?.let { v -> n.track(p)?.let { tr -> n.withTracks(n.tracks.map { if (it === tr) tr.with(t, v, ease) else it }) } } ?: n else n
            if (m.id == rootId && t > l.length) m.copy(timeline = (m.timeline ?: Timeline()).copy(length = t)) else m
        }
        pickStep(t); Haptics.play(Haptic.CONFIRM)
    }

    /** The action takes the time from [a] to [b]; the time of the frame gets longer if it has to. */
    fun placeAct(a: Float, b: Float) {
        val p = act ?: return; val ks = actKeys.ifEmpty { return }
        val x = ks.first().t; val y = ks.last().t; val one = ks.size == 1
        val from = a.coerceIn(0f, MAX - 50f); val to = if (one) from else b.coerceIn(from + 10f, MAX)
        val k = if (one || y - x < 1f) 1f else (to - from) / (y - x)
        val at = ks.indexOfFirst { abs(it.t - time) < SAME }
        val ids = actors().mapTo(HashSet()) { it.id }
        edit(ids + listOfNotNull(rootId), "motion-place-$p") { n ->
            val m = if (n.id in ids) n.withTracks(n.tracks.map { tr -> if (tr.prop == p) tr.copy(keys = tr.keys.map { it.copy(t = (from + (it.t - x) * k).coerceAtLeast(0f)) }) else tr }) else n
            if (m.id == rootId && to > (m.timeline?.length ?: 2000f)) m.copy(timeline = (m.timeline ?: Timeline()).copy(length = to)) else m
        }
        actKeys.getOrNull(at)?.let { pickStep(it.t) }
    }

    /** The beginning and the end at once, and a look at how that goes. */
    fun setEnds(f: (Node) -> Pair<Val, Val>?) {
        val p = act ?: return
        edit(actors().map { it.id }) { n ->
            val tr = n.track(p) ?: return@edit n; val (a, b) = f(n) ?: return@edit n
            if (tr.keys.size < 2) n else n.withTracks(n.tracks.map { if (it === tr) tr.copy(off = false, keys = listOf(tr.keys.first().copy(at = a, bend = emptyList()), tr.keys.last().copy(at = b, bend = emptyList()))) else it })
        }
        Haptics.play(Haptic.CONFIRM)
        actKeys.takeIf { it.size > 1 }?.let { preview(it.first().t, it.last().t + 250f) }
    }

    fun removeAct() { val p = act ?: return; removeTrack(actors().map { it.id }, p); dropAct() }

    /**
     * While the beginning or the end of an action is set up, something else of a layer changed on the canvas becomes an action
     * beside it: this way at the one end, and as designed at the other.
     */
    private fun bothEnds(base: List<Node>, out: List<Node>): List<Node> {
        if (pane != MotionPane.ACTION || out === base) return out
        val ks = actKeys; if (ks.size < 2) return out
        val a = ks.first().t; val b = ks.last().t
        val first = abs(time - a) < SAME; if (!first && abs(time - b) >= SAME) return out
        val was = HashMap<String, Node>(base.size * 2); for (n in base) was[n.id] = n
        return out.map { n ->
            val o = was[n.id] ?: return@map n
            if (o === n || n.tracks === o.tracks || n.tracks.all { o.track(it.prop) != null }) return@map n
            n.withTracks(n.tracks.map { tr ->
                if (o.track(tr.prop) != null) return@map tr
                val now = tr.keyAt(time) ?: return@map tr; val rest = MProps.of(tr.prop)?.let { it.rest ?: it.get(o) } ?: return@map tr
                tr.copy(keys = if (first) listOf(Key(a, now.at, ease), Key(b, rest, ease)) else listOf(Key(a, rest, ease), Key(b, now.at, ease)))
            })
        }
    }

    // ------------------------------------------------------------------ all a layer does at once

    /** What the layers do, from the end to the beginning. */
    fun reverse(ids: Collection<String>) {
        edit(ids) { n ->
            val (a, b) = n.span() ?: return@edit n
            val m = n.withTracks(n.tracks.map { tr ->
                val k = tr.keys
                // (how a key is come to belongs to the key after: turned round, that is the other of the two)
                tr.copy(keys = k.indices.reversed().map { i -> k[i].copy(t = a + b - k[i].t, ease = k.getOrNull(i + 1)?.ease?.reversed() ?: Ease(), bend = if (k[i].bend.size == 4) k[i].bend.drop(2) + k[i].bend.take(2) else emptyList()) })
            })
            val c = n.motion?.clips.orEmpty()
            if (c.isEmpty()) m else m.withClips(c.map { x ->
                val other = when (x.phase) { ClipPhase.IN -> ClipPhase.OUT; ClipPhase.OUT -> ClipPhase.IN; else -> x.phase }
                x.copy(start = (a + b - x.start - x.length).coerceAtLeast(0f), phase = if (Looks.of(x.look)?.phases?.contains(other) == true) other else x.phase, ease = x.ease.reversed())
            }.sortedBy { it.start })
        }
        keys = emptySet(); clip = null; Haptics.play(Haptic.CONFIRM)
    }

    /** What the layers do, as a whole, begins at the playhead. */
    fun startHere(ids: Collection<String>) {
        val map = state.restMap; val first = ids.mapNotNull { map[it]?.span()?.first }.minOrNull() ?: return
        val d = time - first; if (abs(d) < SAME) return
        edit(ids) { n -> n.withTimes(n) { (it + d).coerceAtLeast(0f) } }
        keys = emptySet(); clip = null; Haptics.play(Haptic.CONFIRM)
    }

    /** All of a layer's motion, whatever is picked in it. */
    fun copyAll() { keys = emptySet(); clip = null; sound = null; copy() }

    companion object {
        /** The longest a timeline can be. */
        const val MAX = 600_000f
    }
}

/** The same curve, gone the other way. */
internal fun Ease.reversed(): Ease = when (kind) {
    app.maket.model.ProtoEasing.EASE_IN -> copy(kind = app.maket.model.ProtoEasing.EASE_OUT); app.maket.model.ProtoEasing.EASE_OUT -> copy(kind = app.maket.model.ProtoEasing.EASE_IN)
    app.maket.model.ProtoEasing.EASE_IN_BACK -> copy(kind = app.maket.model.ProtoEasing.EASE_OUT_BACK); app.maket.model.ProtoEasing.EASE_OUT_BACK -> copy(kind = app.maket.model.ProtoEasing.EASE_IN_BACK)
    app.maket.model.ProtoEasing.CUSTOM_BEZIER -> if (bezier.size == 4) copy(bezier = listOf(1f - bezier[2], 1f - bezier[3], 1f - bezier[0], 1f - bezier[1])) else this
    else -> this
}

/** The start and the end of everything a layer does on its timeline. */
fun Node.span(): Pair<Float, Float>? {
    var a = Float.MAX_VALUE; var b = -1f
    for (t in tracks) for (k in t.keys) { a = min(a, k.t); b = max(b, k.t) }
    for (c in motion?.clips.orEmpty()) { a = min(a, c.start); b = max(b, c.start + c.length) }
    return if (b < 0f) null else a to b
}
