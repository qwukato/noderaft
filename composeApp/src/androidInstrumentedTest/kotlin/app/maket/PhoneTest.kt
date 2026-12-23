// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.maket.data.AppSettings
import app.maket.data.VideoStore
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.PlayScreen
import app.maket.editor.VideoStage
import app.maket.platform.openVideo
import app.maket.platform.videoInfo
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** On an emulator: videos, glass and 3D as Android draws them (pictures go to the branch android-shots). */
@RunWith(AndroidJUnit4::class)
class PhoneTest {
    private val auto get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private lateinit var scene: ActivityScenario<MainActivity>

    @Before
    fun start() {
        scene = ActivityScenario.launch(MainActivity::class.java)
        Thread.sleep(25000)
        File(VideoStore.path(TestClip.NAME)).apply { parentFile?.mkdirs(); writeBytes(TestClip.bytes) }
    }

    private fun shot(name: String): Bitmap {
        val b = auto.takeScreenshot()
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun red(b: androidx.compose.ui.graphics.ImageBitmap): Int {
        val s = b.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val c = s.getPixel(s.width / 2, s.height * 3 / 4); val top = s.getPixel(s.width / 2, s.height / 16)
        assertTrue("the blue band is on top: ${Integer.toHexString(top)} / ${Integer.toHexString(c)}", (top and 255) > 120 && (c and 255) < 80)
        return c shr 16 and 255
    }

    @Test
    fun videoPlaysInTime() {
        val path = VideoStore.path(TestClip.NAME)
        val info = runBlocking { videoInfo(path) }
        assertNotNull(info); info!!
        assertEquals(160 to 120, info.width to info.height); assertTrue(info.sound); assertTrue("${info.length}", abs(info.length - 2f) < 0.3f)
        val p = openVideo(path, 160, 120)!!
        try {
            val t0 = System.nanoTime(); var first: androidx.compose.ui.graphics.ImageBitmap? = null
            while (first == null && System.nanoTime() - t0 < 10e9) { first = p.frame(); Thread.sleep(8) }
            assertNotNull("the first picture comes while it stands", first)
            assertTrue(red(first!!) < 60)
            p.play(); val began = System.nanoTime(); var n = 0; var last = 0
            while (!p.ended && System.nanoTime() - began < 10e9) { p.frame()?.let { n++; last = red(it) }; Thread.sleep(8) }
            android.util.Log.i("Noderaft", "video: $n pictures, last $last, ${(System.nanoTime() - began) / 1e9} s")
            assertTrue("ends", p.ended); assertTrue("$n pictures", n > 10); assertTrue("goes on: $last", last > 150)
        } finally { p.close() }
    }

    @Test
    fun playMode() {
        val doc = TestClip.document()
        scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = false) { PlayScreen(remember { EditorState(doc) }) {} } } }
        Thread.sleep(6000)
        assertTrue("plays", VideoStage.playing?.isPlaying("v") == true); assertNotNull(VideoStage.playing?.picture("v"))
        shot("play_1"); Thread.sleep(700); shot("play_2")
    }

    @Test
    fun editor() {
        val doc = TestClip.document()
        // (twice: a freshly booted emulator may start the activity anew in between)
        repeat(2) {
            scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = false) { EditorScreen(doc, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf("v")) } } }
            Thread.sleep(6000)
        }
        shot("editor")
    }
}
