// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.MyIcons
import app.maket.editor.iconNode
import app.maket.editor.outline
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
}
