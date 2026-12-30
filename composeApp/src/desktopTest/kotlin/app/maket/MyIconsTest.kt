// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.MyIcons
import app.maket.editor.iconNode
import app.maket.editor.outline
import app.maket.editor.placeMine
import app.maket.editor.vectorDrawableToSvg
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The user's own icons: what becomes one shape of one colour and what stays as it is. */
class MyIconsTest {
    private fun inside(p: androidx.compose.ui.graphics.Path, x: Float, y: Float): Boolean {
        val dot = androidx.compose.ui.graphics.Path().apply { addRect(androidx.compose.ui.geometry.Rect(x - 0.1f, y - 0.1f, x + 0.1f, y + 0.1f)) }
        return !androidx.compose.ui.graphics.Path().also { it.op(p, dot, androidx.compose.ui.graphics.PathOperation.Intersect) }.isEmpty
    }

    @Test
    fun linesBecomeAShape() {
        val a = assertNotNull(MyIcons.artOf("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#111" stroke-width="2"><circle cx="12" cy="12" r="10"/><path d="M8 14s1.5 2 4 2 4-2 4-2"/></svg>"""))
        val p = assertNotNull(a.path)
        assertTrue(inside(p, 12f, 2f)); assertTrue(inside(p, 12f, 16f)); assertTrue(!inside(p, 12f, 7f))
        // …and the layer made of it has the same hole
        val n = iconNode(p, "x", 48f, 0xFF000000)
        assertTrue(!inside(n.outline(), 24f, 14f)); assertTrue(inside(n.outline(), 24f, 4f))
    }

    @Test
    fun holesStay() {
        val svg = vectorDrawableToSvg("""<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#FF000000" android:fillType="evenOdd" android:pathData="M12,2a10,10 0 1,0 0,20a10,10 0 1,0 0,-20zM12,7a5,5 0 1,1 0,10a5,5 0 1,1 0,-10z"/></vector>""")!!
        val p = assertNotNull(MyIcons.artOf(svg)?.path)
        assertTrue(!inside(p, 12f, 12f)); assertTrue(inside(p, 12f, 4f))
    }

    @Test
    fun coloursStay() {
        val a = assertNotNull(MyIcons.artOf("""<svg xmlns="http://www.w3.org/2000/svg" width="48" height="32"><rect width="48" height="11" fill="#fff"/><rect y="11" width="48" height="10" fill="#1746c4"/></svg>"""))
        assertNull(a.path); assertTrue(a.nodes.size >= 2)
        assertNull(MyIcons.artOf("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\"></svg>"))
        assertNull(MyIcons.artOf("not an icon at all"))
    }

    private fun add(vararg f: Pair<String, ByteArray>) = kotlinx.coroutines.runBlocking { MyIcons.add(f.toList()) }
    private fun drop(ids: List<String>) = kotlinx.coroutines.runBlocking { ids.forEach { MyIcons.delete(it) } }

    @Test
    fun saysWhatCameOfAdding() {
        app.maket.ui.I18n.language = app.maket.ui.AppLanguage.EN
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M3 3h18v18h-7z" fill="#123"/></svg>""".encodeToByteArray()
        fun said(r: MyIcons.Added, vararg f: Pair<String, ByteArray>, pasted: Boolean = false) = app.maket.editor.iconsSaid(r, f.toList(), pasted)
        val a = add("ic_my-mark.svg" to svg)
        try {
            assertEquals(1, a.new.size); assertEquals("my mark", MyIcons.list.first().name); assertEquals(setOf(a.new[0]), MyIcons.fresh)
            assertEquals("Icon added", said(a, "ic_my-mark.svg" to svg))
            // The same once more: it is said and shown, not added
            val b = add("other.svg" to svg)
            assertTrue(b.new.isEmpty()); assertEquals(a.new, b.same); assertEquals("You already have this icon", said(b, "other.svg" to svg))
            val text = "notes.txt" to "hello".encodeToByteArray()
            assertEquals("This file won’t do: SVG, PNG, JPG or XML is needed", said(add(text), text))
            val none = "Icon.svg" to ByteArray(0)
            assertEquals("The clipboard is empty: copy SVG code first", said(add(none), none, pasted = true))
            assertEquals("There is no SVG code in the clipboard", said(add(text), text, pasted = true))
            // It is on the disk, not only in the list
            assertTrue(a.new[0] in assertNotNull(app.maket.platform.readTextFile(app.maket.platform.appDataDir() + "/icons.json")))
        } finally { drop(a.new) }
        assertTrue(MyIcons.list.none { it.id == a.new[0] })
    }

    @Test
    fun picturesAreIconsToo() {
        val bmp = java.awt.image.BufferedImage(1200, 600, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        bmp.createGraphics().apply { color = java.awt.Color.RED; fillOval(100, 50, 1000, 500); dispose() }
        val png = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(bmp, "png", it) }.toByteArray()
        val r = add("logo.png" to png)
        try {
            assertEquals(1, r.new.size)
            val o = MyIcons.list.first { it.id == r.new[0] }
            val art = assertNotNull(MyIcons.art(o))
            assertNull(art.path); assertEquals(1, art.images.size)
            val n = art.nodes.single { it.type == app.maket.model.NodeType.IMAGE }
            assertEquals(48f, n.w, 0.1f); assertEquals(24f, n.h, 0.1f)
            assertTrue(o.svg.length < 100_000, "${o.svg.length}")
            // On the canvas, and in the place of an icon that was there
            val doc = app.maket.model.Document("d", "", listOf(app.maket.model.Page("p", "", nodes = listOf(iconNode(assertNotNull(MyIcons.artOf("<svg viewBox='0 0 24 24'><path d='M2 2h20v20z'/></svg>")?.path), "old", 60f, 0xFF000000).copy(id = "i", x = 100f, y = 100f)))))
            val s = app.maket.editor.EditorState(doc)
            s.selection = setOf("i")
            s.placeMine(o, art, true)
            val put = s.nodes.single()
            assertEquals(app.maket.model.NodeType.IMAGE, put.type); assertEquals("i", put.id); assertEquals("Icon / logo", put.name)
            assertEquals(60f, put.w, 0.1f); assertEquals(30f, put.h, 0.1f); assertEquals(130f, put.x + put.w / 2f, 0.1f); assertEquals(130f, put.y + put.h / 2f, 0.1f)
            assertEquals(1, s.document.images.size); assertTrue(put.imageId in s.document.images)
            s.undo(); assertEquals(app.maket.model.NodeType.PATH, s.nodes.single().type)
            s.clearSelection(); s.placeMine(o, art, false)
            assertEquals(1, s.nodes.count { it.type == app.maket.model.NodeType.IMAGE })
        } finally { drop(r.new) }
    }

    @Test
    fun svgIsFoundInAnyText() {
        val jsx = """
            export const Heart = ({ size = 24, color, ...rest }) => (
              <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke={color} strokeWidth={2} strokeLinecap="round" className="h" {...rest}>
                {/* the heart */}
                <path d={"M4 4L20 20"} fillRule='evenodd' />
              </svg>
            )""".trimIndent()
        val s = app.maket.editor.svgsIn(jsx).single()
        assertTrue("stroke-width=\"2\"" in s && "stroke-linecap=" in s && "{" !in s && "currentColor" in s, s)
        assertNotNull(MyIcons.artOf(s)?.path)
        val page = "<html><body><svg viewBox='0 0 8 8'><rect width='8' height='8'/></svg><p>and</p><svg viewBox='0 0 8 8'><svg><circle cx='4' cy='4' r='4'/></svg></svg></body></html>"
        assertEquals(2, app.maket.editor.svgsIn(page).size)
        val plain = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 8 8\"><rect width=\"8\" height=\"8\"/></svg>"
        assertEquals(listOf(plain), app.maket.editor.svgsIn("Here you are:\n```svg\n$plain\n```\nEnjoy"))
        assertEquals(listOf(plain), app.maket.editor.svgsIn(".a{background:url(\"data:image/svg+xml;base64," + java.util.Base64.getEncoder().encodeToString(plain.toByteArray()) + "\")}"))
        assertEquals(listOf(plain), app.maket.editor.svgsIn("url('data:image/svg+xml," + java.net.URLEncoder.encode(plain, "UTF-8").replace("+", "%20") + "')"))
        assertTrue(app.maket.editor.svgsIn("nothing here").isEmpty())
        assertEquals(1, app.maket.editor.svgsIn("""<?xml version="1.0"?><vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#fff" android:pathData="M2 2h20v20z"/></vector>""").size)
    }
}
