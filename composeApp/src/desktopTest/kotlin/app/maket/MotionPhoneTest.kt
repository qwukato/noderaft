// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import app.maket.data.AppSettings
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.MotionPane
import app.maket.model.ClipPhase
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.Timeline
import app.maket.motion.Looks
import app.maket.motion.track
import app.maket.motion.tracks
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Motion under a finger: an action from its beginning to its end, a layer held, pages that change under a ruler that stands still. */
class MotionPhoneTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun doc() = Document(
        "d", "Звезда", listOf(Page("p1", "Страница 1", listOf(
            Node("f", NodeType.FRAME, "Экран", null, 0f, 0f, 390f, 520f, fills = listOf(Fill(0xFFF7F2FA)), timeline = Timeline(2000f)),
            Node("b", NodeType.RECT, "Кнопка", "f", 95f, 420f, 200f, 56f, cornerRadius = 28f, fills = listOf(Fill(0xFF6750A4))),
            Node("t", NodeType.TEXT, "Заголовок", "f", 60f, 340f, 270f, 40f, text = "Привет, звезда", fontSize = 32f, fills = listOf(Fill(0xFF1D1B20))),
            Node("s", NodeType.STAR, "Звезда", "f", 115f, 120f, 160f, 160f, innerRatio = 0.5f, fills = listOf(Fill(0xFFFFB300))),
        ))),
    )

    private inner class Hand(val scene: ImageComposeScene, val k: Float, val st: EditorState) {
        var t = 1000L
        fun frames(n: Int) = repeat(n) { scene.render(t * 1_000_000L).close(); t += 16 }
        fun image(): Image = scene.render(t * 1_000_000L)
        fun shot(name: String) { File(out, "$name.png").writeBytes(image().encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        private fun touch(e: PointerEventType, p: Offset) = scene.sendPointerEvent(e, p, timeMillis = t, type = PointerType.Touch)
        fun tap(x: Float, y: Float) { val p = Offset(x * k, y * k); touch(PointerEventType.Press, p); frames(3); touch(PointerEventType.Release, p); frames(30) }
        fun hold(x: Float, y: Float) { val p = Offset(x * k, y * k); touch(PointerEventType.Press, p); frames(50); shot("mophone_holding"); touch(PointerEventType.Release, p); frames(30) }
        fun drag(a: Offset, b: Offset) { touch(PointerEventType.Press, a); frames(2); for (i in 1..16) { touch(PointerEventType.Move, a + (b - a) * (i / 16f)); frames(1) }; touch(PointerEventType.Release, b); frames(20) }
        val desk get() = st.motion
        fun node(id: String) = st.restMap.getValue(id)
    }

    private fun phone(w: Int = 412, h: Int = 892, k: Float = 2f, expressive: Boolean = true, dark: Boolean = false, settings: AppSettings = AppSettings(showHints = false), d: Document = doc(), act: Hand.() -> Unit) {
        I18n.language = AppLanguage.RU
        var st: EditorState? = null
        val scene = ImageComposeScene((w * k).toInt(), (h * k).toInt(), Density(k)) { MaketTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, expressive = expressive) { Surface(Modifier.fillMaxSize()) { app.maket.ui.components.SheetHost { EditorScreen(d, settings, {}, {}, {}, onState = { st = it }) } } } }
        try {
            repeat(8) { scene.render(it * 16_000_000L).close() }; Thread.sleep(200)
            Hand(scene, k, st!!).apply { frames(20) }.act()
        } finally { scene.close(); I18n.language = AppLanguage.EN }
    }

    @Test
    fun anActionFromItsBeginningToItsEnd() = phone {
        desk.enter(); frames(40); shot("mophone_which")
        st.select("s", false); frames(30); shot("mophone_empty")
        desk.goInto(MotionPane.ADD); frames(40); shot("mophone_add")
        desk.openAct("star"); frames(40); shot("mophone_star")
        assertEquals(MotionPane.ACTION, desk.pane)
        assertEquals(listOf(0f, 1000f), node("s").track("star")!!.keys.map { it.t })
        // What is set goes to the step in hand, and to that one only
        desk.set(listOf("s"), "star", "a") { it.copy(v = listOf(0.2f) + it.v.drop(1)) }
        assertEquals(listOf(0.2f, 0.5f), node("s").track("star")!!.keys.map { it.at.v[0] })
        desk.pickStep(1000f); desk.set(listOf("s"), "star", "a") { it.copy(v = listOf(0.8f) + it.v.drop(1)) }
        assertEquals(listOf(0.2f, 0.8f), node("s").track("star")!!.keys.map { it.at.v[0] })
        // The layer pulled away at the beginning: it comes from there to its own place
        desk.pickStep(0f); frames(30)
        val c = st.toScreen(Offset(195f, 200f)); drag(c, c + Offset(-60f, 0f) * st.scale)
        val m = assertNotNull(node("s").track("move"), "the way became an action")
        assertEquals(listOf(0f, 1000f), m.keys.map { it.t })
        assertTrue(m.keys[0].at.v[0] < -30f, "it begins there: ${m.keys}"); assertEquals(0f, m.keys[1].at.v[0], 0.01f, "and ends where it was designed")
        assertEquals(115f, node("s").x, 0.01f, "the design is as it was")
        // Play shows it from its beginning, and the step is in hand again
        desk.pickStep(1000f); desk.play(); assertEquals(0f, desk.playTime); frames(20); desk.stop(); assertEquals(1000f, desk.time)
        // Longer than the time there is: that gets longer
        desk.placeAct(500f, 3000f); assertEquals(listOf(500f, 3000f), node("s").track("star")!!.keys.map { it.t }); assertEquals(3000f, desk.line.length); assertEquals(3000f, desk.time)
        desk.addStep(); assertEquals(3, desk.actKeys.size); frames(40); shot("mophone_steps")
        // Out of it: to the page it was come from
        assertTrue(desk.goBack()); assertEquals(MotionPane.TIME, desk.pane); assertNull(desk.act); frames(40); shot("mophone_time")
        desk.goTo(MotionPane.LAYER); frames(40); shot("mophone_layer")
        // Taken back to before it was made, it is no longer set up
        desk.openAct("opacity"); frames(30); assertEquals(MotionPane.ACTION, desk.pane); st.undo(); frames(30)
        assertNull(node("s").track("opacity")); assertEquals(MotionPane.LAYER, desk.pane)
        // Another layer in hand: its own page
        desk.openAct("star"); frames(20); st.select("t", false); frames(20); assertEquals(MotionPane.LAYER, desk.pane); assertNull(desk.act)
        // Nothing in hand: the timeline again; the frame itself: its layers are offered
        st.select("s", false); frames(4); desk.openAct("star"); frames(20); st.clearSelection(); frames(20); assertEquals(MotionPane.TIME, desk.pane); assertNull(desk.act)
        st.select("f", false); frames(20); desk.goInto(MotionPane.ADD); frames(40); shot("mophone_frame")
    }

    @Test
    fun theUsualWays() = phone {
        desk.enter(); st.select("s", false); frames(30)
        desk.openAct("star"); frames(30)
        // (one tap: both ends, and a look at it that comes back)
        desk.setEnds { n -> n.track("star")!!.keys.last().at.let { it.copy(v = listOf(1f) + it.v.drop(1)) to it } }
        assertTrue(desk.playing); frames(100); assertTrue(!desk.playing); assertEquals(0f, desk.time)
        assertEquals(listOf(1f, 0.5f), node("s").track("star")!!.keys.map { it.at.v[0] })
        // The other way round
        desk.goBack(); desk.reverse(listOf("s")); assertEquals(listOf(0.5f, 1f), node("s").track("star")!!.keys.map { it.at.v[0] })
        desk.seek(700f); desk.startHere(listOf("s")); assertEquals(listOf(700f, 1700f), node("s").track("star")!!.keys.map { it.t })
        desk.addClip(Looks.forLayer(node("s"), ClipPhase.IN).first { ClipPhase.OUT in it.phases }, ClipPhase.IN)
        desk.copyAll(); st.select("b", false); frames(4); desk.paste()
        assertEquals(1, node("b").motion!!.clips.size); assertTrue(node("b").tracks.isEmpty(), "a button has no rays")
        val span = node("s").motion!!.clips[0].let { it.start to it.length }
        desk.reverse(listOf("s")); desk.reverse(listOf("s")); node("s").motion!!.clips[0].let { assertEquals(span.first, it.start, 0.01f); assertEquals(span.second, it.length, 0.01f); assertEquals(ClipPhase.IN, it.phase) }
    }

    @Test
    fun aLayerHeld() {
        for (e in listOf(true, false)) phone(expressive = e, dark = !e) {
            desk.enter(); st.select("s", false); frames(30); desk.openAct("rotate"); desk.goBack(); st.select("b", false); frames(20); desk.openAct("opacity"); desk.goBack(); frames(50)
            shot("mophone_rows_${if (e) "e" else "m"}")
            val y = 892f - desk.height / k + 24f + 56f + 36f + 22f
            assertEquals(setOf("b"), st.selection)
            // (the star is the upper of the two: its row, past its name)
            hold(300f, y); shot("mophone_held_${if (e) "e" else "m"}")
            assertEquals(setOf("s"), st.selection); assertNotNull(node("s").track("rotate"))
        }
    }

    /** From page to page: what is over the pages doesn't move a pixel, and the page comes from the side it lies on. */
    @Test
    fun theRulerStandsStill() = phone(k = 1f) {
        desk.enter(); st.select("s", false); frames(30); desk.openAct("star"); desk.goBack(); desk.goTo(MotionPane.LAYER); desk.goTo(MotionPane.TIME); frames(60)
        val top = (892f - desk.height).toInt()
        fun head(i: Image) = i.toComposeImageBitmap().toPixelMap(0, top + 30, 412, 24 + 56 + 36 - 32).buffer.copyOf()
        for (to in listOf(MotionPane.LAYER, MotionPane.LOOKS, MotionPane.TIME)) {
            val was = head(image()); desk.goTo(to)
            for (f in 0 until 24) { frames(1); val i = image(); if (f % 4 == 1) File(out, "mophone_to_${to}_$f.png").writeBytes(i.encodeToData(EncodedImageFormat.PNG)!!.bytes); val now = head(i); assertTrue(was.indices.count { a -> was[a] != now[a] } < 4, "the top moved on the way to $to, frame $f") }
        }
    }

    /** Small, dark, the other design, large: pictures to look at. */
    @Test
    fun looks() {
        for ((name, w, h, e, dark) in listOf(L("e", 412, 892, true, false), L("m", 412, 892, false, false), L("d", 412, 892, false, true), L("s", 360, 640, true, true))) phone(w, h, expressive = e, dark = dark, settings = AppSettings(showHints = name == "e" || name == "s", lesson = 9)) {
            desk.enter(); frames(40); st.select("s", false); frames(20); desk.goInto(MotionPane.ADD); frames(40); shot("mophone_${name}_add")
            desk.openAct("rotate"); desk.pickStep(1000f); desk.set(listOf("s"), "rotate", "r") { it.copy(v = listOf(360f)) }; frames(40); shot("mophone_${name}_rotate")
            desk.goBack(); desk.openAct("fill/0"); frames(40); shot("mophone_${name}_fill"); desk.goBack()
            desk.goTo(MotionPane.LAYER); frames(40); shot("mophone_${name}_layer")
            desk.goTo(MotionPane.LOOKS); desk.addClip(Looks.forLayer(node("s"), ClipPhase.IN)[2], ClipPhase.IN); frames(40); shot("mophone_${name}_looks")
            desk.goTo(MotionPane.TIME); frames(40); shot("mophone_${name}_time")
            desk.clip = null; desk.openAct("rotate"); desk.goInto(MotionPane.EASE); frames(40); shot("mophone_${name}_ease"); desk.goBack(); desk.goBack()
            desk.goInto(MotionPane.SETUP); frames(40); shot("mophone_${name}_setup"); desk.goBack(); assertTrue(abs(desk.time) < 1f || desk.time > 0f)
        }
    }
    private data class L(val name: String, val w: Int, val h: Int, val e: Boolean, val dark: Boolean)
}
