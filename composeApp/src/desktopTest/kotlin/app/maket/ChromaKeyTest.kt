// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.EditorState
import app.maket.editor.ImageCache
import app.maket.model.Document
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.platform.readPixelsArgb
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Removing a photo's background by its colour, on a small picture and on one bigger than memory likes. */
@OptIn(ExperimentalEncodingApi::class)
class ChromaKeyTest {
    /** A red square in the middle of a green backdrop. */
    private fun photo(w: Int, h: Int): String {
        val b = Bitmap().apply { allocN32Pixels(w, h) }
        Canvas(b).apply {
            clear(0xFF12B040.toInt())
            drawRect(Rect.makeXYWH(w * 0.25f, h * 0.25f, w * 0.5f, h * 0.5f), Paint().apply { color = 0xFFCC2222.toInt() })
        }
        return Base64.Default.encode(Image.makeFromBitmap(b).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test
    fun backdropGoesSubjectStays() {
        for ((w, h) in listOf(80 to 60, 2600 to 1800)) {
            val bmp = assertNotNull(ImageCache().getKeyed("p", mapOf("p" to photo(w, h)), 0xFF12B040, 0.18f, 0.12f))
            assertTrue(bmp.width.toLong() * bmp.height <= 3_100_000)
            val px = IntArray(1)
            readPixelsArgb(bmp, px, 3, 3, 1, 1)
            assertEquals(0, px[0] ushr 24, "backdrop at ${w}x$h")
            readPixelsArgb(bmp, px, bmp.width / 2, bmp.height / 2, 1, 1)
            assertEquals(255, px[0] ushr 24, "subject at ${w}x$h")
        }
    }

    @Test
    fun eachPickIsOneUndo() {
        val s = EditorState(Document("d", "d", listOf(Page("p", "p", listOf(Node("a", NodeType.IMAGE, "a", null, 0f, 0f, 80f, 60f, imageId = "p"))))))
        fun key() = s.nodes.single().chromaKey
        s.updateNode("a") { it.copy(chromaKey = 0xFF12B040) }
        s.updateNode("a") { it.copy(chromaKey = 0xFF000000) }
        s.undo(); assertEquals(0xFF12B040, key())
        s.undo(); assertEquals(0L, key())
        s.redo(); assertEquals(0xFF12B040, key())
        // A slider moved right after an undo is a step of its own
        s.selection = setOf("a")
        s.updateSelected("tol") { it.copy(chromaTol = 0.3f) }
        s.undo(); s.updateSelected("tol") { it.copy(chromaTol = 0.5f) }
        s.undo(); assertEquals(0.18f, s.nodes.single().chromaTol)
    }
}
