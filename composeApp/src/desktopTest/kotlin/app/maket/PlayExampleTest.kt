// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.ImageCache
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.withFittedTexts
import app.maket.model.Example
import app.maket.model.allInteractions
import app.maket.model.unionBounds
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The file a newcomer sees first: its links work, and pictures of both pages in both languages. */
class PlayExampleTest {
    @Test
    fun exampleIsSound() {
        for (lang in listOf(AppLanguage.EN, AppLanguage.RU)) {
            I18n.language = lang
            val doc = Example.document(1L)
            I18n.language = AppLanguage.EN
            for (p in doc.pages) {
                val ids = p.nodes.map { it.id }
                assertEquals(ids.size, ids.toSet().size)
                assertTrue(p.nodes.all { it.parentId == null || it.parentId in ids })
                p.nodes.flatMap { it.allInteractions }.mapNotNull { it.target }.forEach { assertTrue(it in ids) }
                p.flows.forEach { assertTrue(it.frameId in ids) }
            }
        }
    }

    @Test
    fun exampleLooks() {
        val dir = File("build/screenshots").apply { mkdirs() }
        for (lang in listOf(AppLanguage.EN, AppLanguage.RU)) for (page in 0..2) {
            I18n.language = lang
            val doc = Example.document(1L)
            val k = 0.9f
            val scene = ImageComposeScene(if (page == 2) 900 else if (page == 1) 1290 else 1240, if (page == 0) 1740 else if (page == 1) 870 else 1220, Density(1f)) {
                MaketTheme(mode = ThemeMode.LIGHT) {
                    val m = rememberTextMeasurer(cacheSize = 512)
                    val nodes = doc.withFittedTexts(m).pages[page].nodes
                    val b = unionBounds(nodes.filter { it.parentId == null })!!
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Color(0xFFDADADA))
                        val tree = buildTree(nodes)
                        translate(20f, 20f) { scale(k, k, Offset.Zero) { translate(-b.left, -b.top) { drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), ImageCache(), pixelScale = k)) } } }
                    }
                }
            }
            try {
                var t = 0L
                repeat(3) { scene.render(t).close(); t += 16_000_000L }
                File(dir, "example_${lang.name.lowercase()}_${page + 1}.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            } finally { scene.close(); I18n.language = AppLanguage.EN }
        }
    }
}
