// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import app.maket.editor.EditorState
import app.maket.editor.PlayScreen
import app.maket.editor.instanceBuild
import app.maket.model.*
import app.maket.ui.theme.MaketTheme
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Timelines in Play mode: a screen's own, a component's, what starts and stops them, and Smart animate between two that move. */
class PlayTimelineTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private class Loop : kotlinx.coroutines.CoroutineDispatcher() {
        private val queue = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue += block }
        fun run() { var left = 10_000; while (left-- > 0) (queue.poll() ?: return).run() }
    }

    private val red = 0xFFFF0000; private val green = 0xFF00C000; private val blue = 0xFF0000FF
    private fun k(t: Float, vararg v: Float) = Key(t, Val(v.toList()), Ease(ProtoEasing.LINEAR))

    private fun screen(id: String, x: Float, time: Timeline? = Timeline(1000f), vararg links: Reaction) =
        Node(id, NodeType.FRAME, id, null, x, 0f, 400f, 800f, fills = listOf(Fill(0xFFFFFFFF)), timeline = time, interactions = links.toList())

    private fun box(id: String, parent: String, x: Float, y: Float, color: Long, motion: NodeMotion? = null, vararg links: Reaction, name: String = id) =
        Node(id, NodeType.RECT, name, parent, x, y, 40f, 40f, fills = listOf(Fill(color)), motion = motion, interactions = links.toList())

    private fun slide(by: Float, t: Float = 1000f) = NodeMotion(listOf(Track("move", listOf(k(0f, 0f, 0f), k(t, by, 0f)))))

    private class Stage(val scene: ImageComposeScene, val loop: Loop) {
        var t = 0L
        fun frames(n: Int) = repeat(n) { loop.run(); scene.render(t).close(); loop.run(); t += 16_000_000L }
        fun ms(n: Int) = frames(n / 16)
        fun tap(x: Float, y: Float) {
            scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), type = PointerType.Touch); frames(3)
            scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), type = PointerType.Touch); frames(1)
        }
        fun picture(): Image { loop.run(); return scene.render(t) }
        /** Where the middle of what is painted [color] is, across and down. */
        fun where(color: Long): Offset? {
            val b = Bitmap.makeFromImage(picture()); var n = 0; var sx = 0L; var sy = 0L
            fun near(a: Int, c: Int) = kotlin.math.abs(a - c) < 40
            val r = (color shr 16 and 255).toInt(); val g = (color shr 8 and 255).toInt(); val bl = (color and 255).toInt()
            for (y in 0 until b.height) for (x in 0 until b.width) { val p = b.getColor(x, y); if (near(p shr 16 and 255, r) && near(p shr 8 and 255, g) && near(p and 255, bl)) { n++; sx += x; sy += y } }
            return if (n < 40) null else Offset(sx.toFloat() / n, sy.toFloat() / n)
        }
    }

    private fun play(nodes: List<Node>, start: String, f: Stage.(PlayAt) -> Unit) {
        val loop = Loop()
        val scene = ImageComposeScene(600, 900, Density(1f), coroutineContext = loop) {
            MaketTheme(expressive = false) { Surface(Modifier.fillMaxSize()) {
                val st = remember { EditorState(Document("d", "d", listOf(Page("p", "p", nodes)), updatedAt = 1L, createdAt = 1L)).apply { playStart = start } }
                PlayScreen(st) {}
            } }
        }
        try { Stage(scene, loop).f(PlayAt) } finally { scene.close() }
    }
    private object PlayAt

    private fun Stage.save(name: String) { File(out, "$name.png").writeBytes(picture().encodeToData(EncodedImageFormat.PNG)!!.bytes) }

    @Test
    fun screenPlaysByItselfAndGoesOnAtItsEnd() {
        val nodes = listOf(
            screen("a", 0f, Timeline(1000f), Reaction(ProtoTrigger.MOTION_END, ProtoAction.NAVIGATE, target = "b", anim = ProtoAnim.SMART, duration = 400, easing = ProtoEasing.LINEAR)), box("r", "a", 20f, 100f, red, slide(300f), name = "dot"),
            screen("b", 500f, Timeline(800f)), box("r2", "b", 520f, 500f, red, NodeMotion(listOf(Track("move", listOf(k(0f, 0f, 0f), k(800f, 100f, 0f))))), name = "dot"),
        )
        play(nodes, "a") {
            frames(6); val at0 = where(red)!!
            ms(480); val mid = where(red)!!; save("timeline_a_mid")
            assertTrue(mid.x > at0.x + 60f, "it moves: $at0 → $mid"); assertEquals(at0.y, mid.y, 2f)
            ms(560); ms(208); val cross = where(red)!!; save("timeline_cross")
            assertTrue(cross.y > at0.y + 60f, "on its way to the other screen: $cross")
            ms(1600); val end = where(red)!!; save("timeline_b_end")
            assertTrue(end.y > cross.y + 60f, "there: $end")
            // b at its end: 520+100+20-500 = 140 of 400
            frames(5); assertEquals(end.x, where(red)!!.x, 0.5f)
        }
    }

    @Test
    fun aComponentHasATimeOfItsOwn() {
        val main = Node("m", NodeType.FRAME, "Comp", null, 1000f, 0f, 300f, 60f, isComponent = true, fills = listOf(Fill(0xFFEEEEEE)), timeline = Timeline(400f, MotionLoop.LOOP))
        val inMain = box("md", "m", 1000f, 10f, blue, slide(260f, 400f))
        val inst = instanceBuild(listOf(main, inMain), "i", Offset(20f, 300f), null) { it }.map { if (it.parentId == null) it.copy(parentId = "a") else it }
        assertEquals(MotionLoop.LOOP, inst.first().timeline?.loop)
        val nodes = listOf(screen("a", 0f, null), main, inMain, box("btn", "a", 20f, 600f, green, null, Reaction(ProtoTrigger.TAP, ProtoAction.MOTION_TOGGLE, target = "i"))) + inst
        play(nodes, "a") {
            frames(6); val xs = ArrayList<Float>(); repeat(30) { frames(3); xs += where(blue)!!.x }
            assertTrue(xs.zipWithNext().count { (a, b) -> b < a - 50f } >= 2, "goes round: $xs")
            val g = where(green)!!; tap(g.x, g.y); frames(3)
            val still = where(blue)!!.x; ms(160); assertEquals(still, where(blue)!!.x, 0.5f)
            tap(g.x, g.y); ms(96); assertTrue(kotlin.math.abs(where(blue)!!.x - still) > 5f, "goes on")
        }
    }

    @Test
    fun aTapStartsIt() {
        val nodes = listOf(screen("a", 0f, Timeline(600f, start = MotionStart.TAP)), box("r", "a", 20f, 100f, red, slide(300f, 600f)))
        play(nodes, "a") {
            frames(10); val x0 = where(red)!!.x; ms(300); assertEquals(x0, where(red)!!.x, 0.5f)
            tap(300f, 700f); ms(800); val x1 = where(red)!!.x; assertTrue(x1 > x0 + 150f, "$x0 → $x1")
            tap(300f, 700f); ms(160); assertTrue(where(red)!!.x < x1 - 50f, "a second tap: again from the start")
        }
    }

    /** What is pressed is where it is seen, not where it was drawn. */
    @Test
    fun whatMovesCanBeTapped() {
        val nodes = listOf(screen("a", 0f, Timeline(300f)), box("r", "a", 20f, 100f, red, slide(300f, 300f), Reaction(ProtoTrigger.TAP, ProtoAction.NAVIGATE, target = "b", anim = ProtoAnim.INSTANT)), screen("b", 500f, null), box("g", "b", 600f, 300f, green))
        play(nodes, "a") {
            frames(6); val x0 = where(red)!!; ms(500); val x1 = where(red)!!
            tap(x0.x, x0.y); ms(100); assertTrue(where(green) == null, "nothing is there any more")
            tap(x1.x, x1.y); ms(100); assertTrue(where(green) != null, "the other screen")
        }
    }

    /** Ticks a check-mark… the screen changes while it moves: the change stays, the move goes on. */
    @Test
    fun changesWhileMoving() {
        val nodes = listOf(screen("a", 0f, Timeline(2000f)), box("r", "a", 20f, 100f, red, slide(300f, 2000f)), box("g", "a", 20f, 300f, green, slide(200f, 2000f)),
            box("b", "a", 100f, 600f, blue, null, Reaction(ProtoTrigger.TAP, ProtoAction.TOGGLE_LAYER, target = "g", anim = ProtoAnim.INSTANT)))
        play(nodes, "a") {
            frames(6); ms(480); val b = where(blue)!!; tap(b.x, b.y); frames(4)
            assertTrue(where(green) == null); val x = where(red)!!.x; ms(480); assertTrue(where(red)!!.x > x + 30f)
            tap(b.x, b.y); frames(4); val g = where(green)!!; val r = where(red)!!
            ms(1600); assertTrue(where(green)!!.x > g.x); assertTrue(where(red)!!.x > r.x)
            val k = (where(red)!!.x - where(green)!!.x); save("timeline_change"); assertTrue(k > 60f, "each at its own end: $k")
        }
    }
}
