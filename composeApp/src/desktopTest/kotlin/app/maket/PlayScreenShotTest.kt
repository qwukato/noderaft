// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.EditorState
import app.maket.editor.PlayScreen
import app.maket.editor.withFittedTexts
import app.maket.model.Example
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** Play mode itself on a phone, a narrow phone and a desktop window: the frame must sit above the toolbar. */
class PlayScreenShotTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun shot(name: String, w: Int, h: Int, density: Float, ru: Boolean, expressive: Boolean = false) {
        I18n.language = if (ru) AppLanguage.RU else AppLanguage.EN
        val doc = Example.document(1L)
        val scene = ImageComposeScene(w, h, Density(density)) {
            MaketTheme(mode = ThemeMode.LIGHT, expressive = expressive) {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    val m = rememberTextMeasurer()
                    val state = remember { EditorState(doc.withFittedTexts(m)) }
                    PlayScreen(state) {}
                }
            }
        }
        try {
            var t = 0L
            repeat(30) { scene.render(t).close(); t += 16_000_000L }
            Thread.sleep(200)
            repeat(30) { scene.render(t).close(); t += 16_000_000L }
            val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return
            File(out, "$name.png").writeBytes(data.bytes)
        } finally {
            scene.close()
            I18n.language = AppLanguage.EN
        }
    }

    /** Every part of the example's frames that reacts to a tap, and whether the tap changes something. */
    @Test
    fun examplePressReport() {
        I18n.language = AppLanguage.EN
        val doc = Example.document(1L)
        val nodes = doc.pages.first().nodes
        val sb = StringBuilder()
        for (f in nodes.filter { it.parentId == null && it.type == app.maket.model.NodeType.FRAME }) {
            val seen = LinkedHashMap<String, Pair<app.maket.editor.PlayHit, androidx.compose.ui.geometry.Offset>>()
            var y = f.y + 2f
            while (y < f.y + f.h) {
                var x = f.x + 2f
                while (x < f.x + f.w) {
                    val w = androidx.compose.ui.geometry.Offset(x, y)
                    app.maket.editor.playHit(nodes, f.id, w)?.let { h -> if (h.feedback) seen.getOrPut(h.unit.id) { h to w } }
                    x += 6f
                }
                y += 6f
            }
            sb.appendLine("== ${f.name}")
            for ((h, w) in seen.values) {
                val o = app.maket.editor.tapComponent(nodes, h, w) { it }
                sb.appendLine("  ${h.unit.name} (${h.root?.libKey ?: "hand-made"}) items=${h.items.size} changes=${o.nodes !== nodes} reaction=${h.reaction?.action}")
            }
        }
        File(out, "play_example_report.txt").writeText(sb.toString())
    }

    @Test fun playPhone() = shot("playscreen_phone", 412 * 2, 900 * 2, 2f, ru = true)
    @Test fun playPhoneExpressive() = shot("playscreen_phone_e", 412 * 2, 900 * 2, 2f, ru = true, expressive = true)
    @Test fun playNarrow() = shot("playscreen_narrow", 360 * 2, 740 * 2, 2f, ru = true)
    @Test fun playDesktop() = shot("playscreen_desktop", 1440, 900, 1f, ru = false)
}
