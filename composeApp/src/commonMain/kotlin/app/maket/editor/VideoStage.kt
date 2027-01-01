// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.ImageBitmap
import app.maket.data.VideoStore
import app.maket.model.Node
import app.maket.model.ProtoAction
import app.maket.model.VideoEnd
import app.maket.model.VideoStart
import app.maket.platform.VideoPlayer
import app.maket.platform.openVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/** What videos show at this moment, for drawing. */
interface VideoPictures {
    fun picture(id: String): ImageBitmap?
    fun version(id: String): Int
}

/**
 * The videos of one screen: which are open, what they show now, and when each starts and stops. Only what is on screen is
 * open; one loop asks all of them for a new picture once per frame, and the canvas is drawn again only when one came.
 */
class VideoStage(private val scope: CoroutineScope, private val onEnd: (String) -> Unit = {}) : VideoPictures {
    class Live internal constructor(internal var node: Node, internal val player: VideoPlayer, internal val size: Int) {
        internal var picture: ImageBitmap? = null
        /** Grows with every new picture: read while drawing, so that a new one is drawn. */
        internal var tick by mutableIntStateOf(0)
        internal var playing by androidx.compose.runtime.mutableStateOf(false)
        internal var muted = node.video?.muted ?: true
        internal var timer: Job? = null
        /** Pictures still to be fetched while it stands (after opening or a jump). */
        internal var owed = 0
        internal var asked = 0
        internal var finished = false
    }

    companion object {
        /** The stage in use (Play mode, or a preview on the canvas): the app pauses it when it goes to the background. */
        var playing: VideoStage? = null
    }

    private val live = mutableStateMapOf<String, Live>()
    private val places = HashMap<String, Float>()
    private var loop: Job? = null

    /** What layer [id] shows now; null = its own first picture. */
    override fun picture(id: String): ImageBitmap? = live[id]?.let { it.tick; it.picture }

    /** Changes whenever [picture] does: glass over a video sees that it moved. */
    override fun version(id: String): Int = live[id]?.tick ?: 0

    fun isPlaying(id: String): Boolean = live[id]?.playing == true
    fun isOpen(id: String): Boolean = live[id] != null
    fun isMuted(id: String): Boolean = live[id]?.muted ?: true
    /** Where layer [id] is, in seconds (read again with every new picture). */
    fun position(id: String): Float? = live[id]?.let { it.tick; it.player.position }

    /**
     * These layers' videos are on screen now, each [pixels] device pixels long on its longer side: new ones open and start as
     * they are set up, the ones that left close. A layer that shows the same file as one that has just left takes it over as
     * it plays: from screen to screen a video goes on without a gap.
     */
    fun show(nodes: List<Node>, pixels: (Node) -> Float, startDelay: Int = 0) {
        val wanted = nodes.filter { it.video?.on == true && it.visible }.associateBy { it.id }
        val leaving = live.filterKeys { it !in wanted }.toMutableMap()
        for ((id, n) in wanted) {
            val clip = n.video ?: continue
            // Another file in the same layer: a new player
            live[id]?.let { if (it.node.video?.file != clip.file) { drop(id, it); places.remove(id) } }
            val had = live[id]
            if (had != null) {
                val old = had.node.video
                had.node = n
                if (old != clip) apply(had, old?.muted != clip.muted)
                continue
            }
            val twin = leaving.entries.firstOrNull { it.value.node.video?.file == clip.file }
            if (twin != null) {
                leaving.remove(twin.key); live.remove(twin.key)
                live[id] = twin.value.also { it.node = n; apply(it, false) }
                continue
            }
            val l = open(n, pixels(n)) ?: continue
            live[id] = l
            when (clip.start) {
                VideoStart.SCREEN -> begin(l, startDelay)
                VideoStart.DELAY -> begin(l, startDelay + clip.delay)
                else -> {}
            }
        }
        for ((id, l) in leaving) drop(id, l)
        run()
    }

    private fun open(n: Node, pixels: Float): Live? {
        val clip = n.video ?: return null
        if (!VideoStore.has(clip.file)) return null
        val long = max(clip.width, clip.height).coerceAtLeast(1)
        // Never larger than it is shown (or than it is): decoding and drawing cost as much as they must
        val side = pixels.roundToInt().coerceIn(160, 2560).coerceAtMost(long)
        val k = side / long.toFloat()
        val p = openVideo(VideoStore.path(clip.file), max(2, (clip.width * k).roundToInt() / 2 * 2), max(2, (clip.height * k).roundToInt() / 2 * 2)) ?: return null
        val l = Live(n, p, side)
        apply(l, true)
        val at = if (clip.resume) places[n.id] ?: clip.from else clip.from
        if (at > 0.01f) p.seek(at)
        l.owed = 1
        return l
    }

    private fun apply(l: Live, sound: Boolean) {
        val c = l.node.video ?: return
        if (sound) l.muted = c.muted
        l.player.volume(if (l.muted || !c.sound) 0f else c.volume.coerceIn(0f, 1f))
        l.player.speed(c.speed.coerceIn(0.25f, 4f))
        l.player.loop(c.end == VideoEnd.LOOP && c.from <= 0.01f && c.until >= c.length - 0.05f)
    }

    private fun drop(id: String, l: Live) {
        places[id] = l.player.position
        l.timer?.cancel()
        l.player.close()
        live.remove(id)
    }

    private fun begin(l: Live, wait: Int) {
        l.timer?.cancel()
        if (wait <= 0) { resume(l); return }
        l.timer = scope.launch { delay(wait.toLong()); resume(l) }
    }

    private fun resume(l: Live) {
        val c = l.node.video ?: return
        if (l.finished || l.player.position >= c.until - 0.05f) { l.player.seek(c.from); l.finished = false }
        l.player.play(); l.playing = true
        run()
    }

    private fun hold(l: Live) { l.timer?.cancel(); l.player.pause(); l.playing = false }

    fun play(id: String) { live[id]?.let { resume(it) } }
    fun pause(id: String) { live[id]?.let { hold(it) } }
    fun toggle(id: String) { live[id]?.let { if (it.playing) hold(it) else resume(it) } }
    fun seek(id: String, seconds: Float) { live[id]?.let { it.player.seek(seconds); it.finished = false; it.owed = 3; run() } }
    fun mute(id: String, on: Boolean = !isMuted(id)) { live[id]?.let { it.muted = on; it.player.volume(if (on) 0f else it.node.video?.volume ?: 1f) } }

    /** Runs a video interaction on layer [id]. */
    fun act(a: ProtoAction, id: String) {
        when (a) {
            ProtoAction.VIDEO_PLAY -> play(id)
            ProtoAction.VIDEO_PAUSE -> pause(id)
            ProtoAction.VIDEO_TOGGLE -> toggle(id)
            ProtoAction.VIDEO_RESTART -> live[id]?.let { it.player.seek(it.node.video?.from ?: 0f); it.finished = false; resume(it) }
            ProtoAction.VIDEO_MUTE -> mute(id)
            else -> {}
        }
    }

    /** A tap on the video itself; true when it answered. */
    fun tapped(id: String): Boolean {
        val l = live[id] ?: return false
        val c = l.node.video ?: return false
        if (!c.tap && c.start != VideoStart.TAP) return false
        if (l.playing) { if (!c.tap) return false; hold(l) } else resume(l)
        return true
    }

    /** The mouse is over these layers now. */
    fun hovered(ids: Set<String>) {
        for ((id, l) in live) if (l.node.video?.start == VideoStart.HOVER) {
            val on = id in ids
            if (on && !l.playing) resume(l) else if (!on && l.playing) hold(l)
        }
    }

    /** The app went to the background (or came back). */
    fun background(on: Boolean) { for (l in live.values) if (l.playing) if (on) l.player.pause() else l.player.play() }

    fun close() {
        loop?.cancel(); loop = null
        live.toList().forEach { (id, l) -> drop(id, l) }
        places.clear()
    }

    /** One frame's work: true while something plays or still owes a picture. */
    private fun step(): Boolean {
        var busy = false
        for ((id, l) in live.toList()) {
            val c = l.node.video ?: continue
            if (l.playing || l.owed > 0) {
                busy = true
                val p = l.player.frame()
                if (p != null) { l.picture = p; l.tick++; l.asked = 0; if (l.owed > 0) l.owed-- }
                // (a file this device can't show: its first picture stays, and nobody waits for ever)
                else if (l.owed > 0 && ++l.asked > 900) { l.owed = 0; l.asked = 0 }
            }
            if (!l.playing) continue
            val trimmed = c.until < c.length - 0.05f
            val over = l.player.ended || trimmed && l.player.position >= c.until - 0.012f
            if (over && !l.finished) {
                when (c.end) {
                    VideoEnd.LOOP -> { l.player.seek(c.from); l.player.play() }
                    VideoEnd.STOP -> { l.finished = true; hold(l) }
                    VideoEnd.REWIND -> { hold(l); l.player.seek(c.from); l.owed = 2 }
                }
                onEnd(id)
            }
        }
        return busy
    }

    private fun run() {
        if (loop?.isActive == true) return
        loop = scope.launch { while (true) { var busy = false; withFrameNanos { busy = step() }; if (!busy) break } }
    }
}
