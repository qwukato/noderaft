// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.runtime.mutableStateMapOf
import app.maket.data.VideoStore
import app.maket.model.MotionLoop
import app.maket.model.Node
import app.maket.model.SoundClip
import app.maket.model.Timeline
import app.maket.model.VideoEnd
import app.maket.model.VideoStart
import app.maket.model.descendantIds
import app.maket.platform.SOUND_RATE
import app.maket.platform.SoundLine
import app.maket.platform.ioDispatcher
import app.maket.platform.nowMillis
import app.maket.platform.openSound
import app.maket.platform.readSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Sounds on a timeline: read from their files once, mixed for the loudspeaker and for a film by the same arithmetic.

private const val PER_MS = SOUND_RATE / 1000f

/** What has been read of sound files. */
object SoundBank {
    /** How loud a file is over its time, 50 values a second, 0..1. */
    private val waves = mutableStateMapOf<String, FloatArray>()
    private val reading = HashSet<String>()
    private val scope = MainScope()
    const val PER_SECOND = 50

    fun wave(file: String): FloatArray? {
        waves[file]?.let { return it }
        if (reading.add(file)) scope.launch { val w = withContext(ioDispatcher) { measure(file) }; waves[file] = w }
        return null
    }

    private fun measure(file: String): FloatArray {
        var out = FloatArray(512); var n = 0; var top = 0; var left = SOUND_RATE / PER_SECOND
        readSound(VideoStore.path(file), 0f) { p, size ->
            var i = 0
            while (i < size) {
                top = max(top, max(abs(p[i].toInt()), abs(p[i + 1].toInt()))); i += 2
                if (--left == 0) { if (n == out.size) out = out.copyOf(n * 2); out[n++] = top / 32768f; top = 0; left = SOUND_RATE / PER_SECOND }
            }
            n < PER_SECOND * 3600
        }
        return out.copyOf(n)
    }

    /** How long a file's sound is, ms; 0 when there is none. */
    suspend fun length(file: String): Float { val w = waves[file] ?: withContext(ioDispatcher) { measure(file) }.also { waves[file] = it }; return w.size * 1000f / PER_SECOND }

    private val cuts = LinkedHashMap<String, ShortArray>()

    /** Ready at once if it was asked for before. */
    fun had(file: String, from: Float, long: Float): ShortArray? = cuts["$file/$from/$long"]

    /** A part of a file: from [from], [long] ms of it. */
    suspend fun cut(file: String, from: Float, long: Float): ShortArray? {
        had(file, from, long)?.let { return it }
        val got = withContext(ioDispatcher) { read(file, from, long) } ?: return null
        keep("$file/$from/$long", got); return got
    }

    private fun keep(key: String, p: ShortArray) { cuts.remove(key); cuts[key] = p; while (cuts.size > 1 && cuts.values.sumOf { it.size.toLong() } > 24_000_000L) cuts.remove(cuts.keys.first()) }

    internal fun read(file: String, from: Float, long: Float): ShortArray? {
        val all = (long * PER_MS).toInt().coerceIn(0, SOUND_RATE * 600) * 2
        val out = ShortArray(all); var n = 0
        readSound(VideoStore.path(file), from / 1000f) { p, size -> val k = min(size, all - n); p.copyInto(out, n, 0, k); n += k; n < all }
        return if (n == 0) null else if (n == all) out else out.copyOf(n)
    }
}

/** A sound in the mix. */
internal class SoundPart(val at: Float, val pcm: ShortArray, val volume: Float, fadeIn: Float, fadeOut: Float, /** Comes again with every round of the timeline; otherwise it has the film's own time. */ val rounds: Boolean, /** Goes round by itself. */ val loops: Boolean) {
    val long = pcm.size / 2
    // (even a sound cut in the middle begins and ends without a click)
    val rise = max(fadeIn * PER_MS, 144f); val fall = max(fadeOut * PER_MS, 144f)
    fun gain(i: Int): Float = volume * min(1f, min(i / rise, (long - i) / fall))
}

/** All that sounds on a timeline. [line] is its length; [round] how long a round is, or 0 when it plays once. */
internal class SoundMix(private val parts: List<SoundPart>, line: Float, round: Float) {
    private val lineN = (line * PER_MS).toLong(); private val roundN = (round * PER_MS).toLong()

    /** The mix from sample [from] on, as much as [out] holds. */
    fun fill(out: ShortArray, from: Long) {
        val n = out.size / 2; val sum = FloatArray(out.size)
        fun add(p: SoundPart, start: Long, end: Long) {
            val a = max(from, start); val b = min(from + n, end)
            var t = a
            while (t < b) {
                val i = ((t - start) % p.long.coerceAtLeast(1)).toInt(); val o = (t - from).toInt() * 2; val g = if (p.loops) p.volume else p.gain(i)
                sum[o] += p.pcm[i * 2] * g; sum[o + 1] += p.pcm[i * 2 + 1] * g; t++
            }
        }
        for (p in parts) {
            if (p.long == 0) continue
            val at = (p.at * PER_MS).toLong()
            if (p.rounds && roundN > 0) { var k = max(0L, from / roundN); while (k * roundN < from + n) { add(p, k * roundN + at, min(k * roundN + lineN, k * roundN + at + p.long)); k++ } }
            else add(p, at, if (p.loops) Long.MAX_VALUE / 4 else if (p.rounds) min(lineN, at + p.long) else at + p.long)
        }
        for (i in out.indices) out[i] = sum[i].roundToInt().coerceIn(-32768, 32767).toShort()
    }
}

internal val Timeline.round: Float get() = when (loop) { MotionLoop.ONCE -> 0f; MotionLoop.LOOP -> length; MotionLoop.PINGPONG -> length * 2f }
internal val Timeline.heard: List<SoundClip> get() = sounds.filter { !it.off && it.volume > 0f && it.at < length && it.lasts > 20f }

private fun SoundClip.part(pcm: ShortArray) = SoundPart(at, pcm, volume, fadeIn, fadeOut, rounds = true, loops = false)

/**
 * Plays a timeline's sounds as it goes: [keep] is told in every frame where the time is. When nobody tells it any more (the app went
 * to the background), it falls silent by itself.
 */
internal class SoundHand(private val scope: CoroutineScope) {
    private var line: SoundLine? = null
    private var start = 0f
    private var what: List<SoundClip> = emptyList()
    private var of: Timeline? = null
    private var job: Job? = null
    /** There is nothing to hear it with (no sound card): not asked again for the same sounds. */
    private var deaf = false
    @kotlin.concurrent.Volatile private var told = 0L

    /** Where the ear is, ms; null while nothing sounds. */
    val ear: Float? get() = line?.let { start + it.heard }

    /** It has been asked for and isn't there yet. */
    val coming: Boolean get() = job?.isActive == true

    fun keep(l: Timeline, at: Float, going: Boolean) {
        told = nowMillis()
        val list = l.heard
        if (!going || list.isEmpty()) { stop(); return }
        val e = ear
        val same = of?.let { it.length == l.length && it.loop == l.loop } == true && what == list
        if (same && (coming || deaf || e != null && abs(e - at) < 220f)) return
        stop(); what = list; of = l
        // (read already: it sounds at once)
        val ready = list.map { c -> SoundBank.had(c.file, c.from, c.lasts) }
        if (ready.all { it != null }) { open(l, list.mapIndexed { i, c -> c.part(ready[i]!!) }, at); return }
        val asked = nowMillis()
        job = scope.launch { val parts = list.mapNotNull { c -> SoundBank.cut(c.file, c.from, c.lasts)?.let { c.part(it) } }; job = null; if (parts.isNotEmpty() && what === list) open(l, parts, at + (if (nowMillis() - told < 200) (nowMillis() - asked).toFloat() else 0f)) }
    }

    private fun open(l: Timeline, parts: List<SoundPart>, at: Float) {
        val mix = SoundMix(parts, l.length, l.round); var pos = (at * PER_MS).toLong(); start = at
        line = openSound { buf -> if (nowMillis() - told > 600) buf.fill(0) else { mix.fill(buf, pos); pos += buf.size / 2 } }
        deaf = line == null
    }

    fun stop() { job?.cancel(); job = null; line?.close(); line = null; what = emptyList(); of = null; deaf = false }
}

// ------------------------------------------------------------------ for a film

/** Videos of the frame that are heard in it. */
private fun talking(nodes: List<Node>, root: String): List<Node> { val ids = nodes.descendantIds(root); return nodes.filter { n -> n.id in ids && n.visible && n.video?.let { it.on && it.sound && !it.muted && it.volume > 0f && it.start <= VideoStart.DELAY } == true } }

internal fun hasSound(nodes: List<Node>, root: String): Boolean = nodes.firstOrNull { it.id == root }?.timeline?.heard?.isNotEmpty() == true || talking(nodes, root).isNotEmpty()

/** The whole sound of a film. */
internal fun filmSound(wish: FilmWish, nodes: List<Node>, root: String): ShortArray? {
    val l = nodes.firstOrNull { it.id == root }?.timeline ?: Timeline()
    val parts = l.heard.mapNotNull { c -> SoundBank.read(c.file, c.from, c.lasts)?.let { c.part(it) } } + talking(nodes, root).mapNotNull { n ->
        val v = n.video!!
        val pcm = SoundBank.read(v.file, v.from * 1000f, (v.until - v.from) * 1000f)?.let { if (abs(v.speed - 1f) < 0.01f) it else faster(it, v.speed.coerceIn(0.25f, 4f)) } ?: return@mapNotNull null
        SoundPart(if (v.start == VideoStart.DELAY) v.delay.toFloat() else 0f, pcm, v.volume.coerceIn(0f, 1f), 0f, 0f, rounds = false, loops = v.end == VideoEnd.LOOP)
    }
    if (parts.isEmpty()) return null
    val frames = wish.moments(l).size * 1000f / wish.fps
    val out = ShortArray((frames * PER_MS).toInt() * 2); val piece = ShortArray(9600)
    val again = if (l.loop == MotionLoop.ONCE && wish.rounds > 1) l.length else l.round
    val mix = SoundMix(parts, l.length, again)
    var i = 0
    while (i < out.size) { mix.fill(piece, i / 2L); piece.copyInto(out, i, 0, min(piece.size, out.size - i)); i += piece.size }
    return out
}

/** The same sound in less (or more) time, as high as it was: short pieces are laid over each other where they fit best. */
internal fun faster(p: ShortArray, speed: Float): ShortArray {
    val n = p.size / 2; val w = 1920; val hop = w / 2; val seek = 480
    if (n < w * 2) return p
    val out = FloatArray(((n / speed).toInt() + w) * 2); var o = 0; var last = 0
    val win = FloatArray(w) { (0.5 - 0.5 * kotlin.math.cos(2.0 * kotlin.math.PI * it / w)).toFloat() }
    while (true) {
        val want = (o * speed).toInt(); var at = want
        if (o > 0) {
            // Where the sound goes on most like what the piece before would have gone on with
            val go = last + hop; var best = -Float.MAX_VALUE; var d = -seek
            while (d <= seek) { val s = want + d; if (s >= 0 && s + hop < n && go + hop < n) { var c = 0f; var j = 0; while (j < hop) { c += p[(go + j) * 2].toFloat() * p[(s + j) * 2]; j += 8 }; if (c > best) { best = c; at = s } }; d += 8 }
        }
        if (at + w >= n || (o + w) * 2 > out.size) break
        for (j in 0 until w) { out[(o + j) * 2] += p[(at + j) * 2] * win[j]; out[(o + j) * 2 + 1] += p[(at + j) * 2 + 1] * win[j] }
        last = at; o += hop
    }
    return ShortArray((o + hop).coerceAtMost(out.size / 2) * 2) { out[it].roundToInt().coerceIn(-32768, 32767).toShort() }
}
