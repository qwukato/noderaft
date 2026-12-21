// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.XmlKind
import app.maket.editor.importAndroidLayout
import app.maket.editor.importSvg
import app.maket.editor.vectorDrawableToSvg
import app.maket.editor.xmlKind
import app.maket.model.NodeType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class XmlImportTest {
    private val vector = """<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
        <path android:fillColor="#FF6750A4" android:pathData="M12,2L2,22h20z"/>
        <group android:translateX="2"><path android:strokeColor="#000" android:strokeWidth="2" android:pathData="M4,4h16"/></group>
    </vector>"""

    private val layout = """<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="vertical" android:padding="16dp">
        <TextView android:layout_width="wrap_content" android:layout_height="wrap_content" android:text="Hello" android:textSize="22sp"/>
        <Button android:layout_width="match_parent" android:layout_height="wrap_content" android:text="Continue"/>
        <LinearLayout android:layout_width="match_parent" android:layout_height="48dp" android:orientation="horizontal">
            <ImageView android:layout_width="40dp" android:layout_height="40dp"/>
            <TextView android:layout_width="0dp" android:layout_weight="1" android:layout_height="wrap_content" android:text="Row"/>
        </LinearLayout>
    </LinearLayout>"""

    @Test
    fun vectorDrawable() {
        assertEquals(XmlKind.VECTOR, xmlKind(vector))
        val svg = assertNotNull(vectorDrawableToSvg(vector))
        val res = assertNotNull(importSvg(svg, "icon"))
        assertTrue(res.nodes.count { it.type == NodeType.PATH } >= 2, "two paths")
        assertEquals(24f, res.width)
    }

    @Test
    fun androidLayout() {
        assertEquals(XmlKind.LAYOUT, xmlKind(layout))
        val res = assertNotNull(importAndroidLayout(layout, "screen"))
        val root = res.nodes.first { it.parentId == null }
        assertEquals(412f, root.w)
        val button = res.nodes.first { it.name == "Button" }
        // match_parent inside 16 dp padding
        assertEquals(380f, button.w, 0.5f)
        assertTrue(res.nodes.any { it.type == NodeType.TEXT && it.text == "Hello" })
        val row = res.nodes.first { it.type == NodeType.TEXT && it.text == "Row" }
        assertTrue(row.w > 200f, "weight 1 fills the row: ${row.w}")
    }
}
