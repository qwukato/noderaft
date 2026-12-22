// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.model.resizeComponent
import app.maket.editor.startProps

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.data.AppSettings
import app.maket.data.Repository
import app.maket.editor.DesignPanel
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.LayersPanel
import app.maket.editor.withFittedTexts
import app.maket.model.Document
import app.maket.model.DocumentMeta
import app.maket.model.normalized
import app.maket.editor.insertLibraryItem
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.home.HomeScreen
import app.maket.ui.settings.SettingsScreen
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import app.maket.editor.drawNodes

/** Renders key screens headlessly into build/screenshots so the UI can be reviewed from CI. */
class ScreenshotTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun shot(name: String, width: Int, height: Int, density: Float, ru: Boolean = false, actions: (ImageComposeScene) -> Unit = {}, content: @Composable () -> Unit) {
        I18n.language = if (ru) AppLanguage.RU else AppLanguage.EN
        val scene = ImageComposeScene(width, height, Density(density)) { content() }
        try {
            var t = 0L
            fun frame() { scene.render(t).close(); t += 16_000_000L }
            repeat(5) { frame() }
            Thread.sleep(300)
            repeat(5) { frame() }
            actions(scene)
            repeat(60) { frame() }
            Thread.sleep(300)
            repeat(60) { frame() }
            val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return
            File(out, "$name.png").writeBytes(data.bytes)
        } finally {
            scene.close()
            I18n.language = AppLanguage.EN
        }
    }

    @Composable
    private fun Themed(dark: Boolean = false, expressive: Boolean = false, content: @Composable () -> Unit) {
        MaketTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, expressive = expressive) {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) { content() }
        }
    }

    private val example: Document by lazy {
        val l = I18n.language
        I18n.language = AppLanguage.EN
        LegacyExample.document(1L).also { I18n.language = l }
    }
    private fun idOf(name: String) = example.pages.first().nodes.first { it.name == name }.id

    @Composable
    private fun fitted(): Document {
        val m = rememberTextMeasurer()
        return remember { example.withFittedTexts(m) }
    }

    @Test
    fun editorDesktopLight() = shot("editor_desktop_light", 1440, 900, 1f) {
        Themed { EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(idOf("Hero card"))) }
    }

    @Test
    fun editorDesktopLightExpressive() = shot("editor_desktop_light_e", 1440, 900, 1f) {
        Themed(expressive = true) { EditorScreen(fitted(), AppSettings(showHints = false, expressiveUi = true), {}, {}, {}, initialSelection = setOf(idOf("Hero card"))) }
    }

    @Test
    fun componentsPanelPhoneExpressive() = shot("components_phone_e", 412 * 2, 900 * 2, 2f) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun editorDesktopDark() = shot("editor_desktop_dark", 1440, 900, 1f) {
        Themed(dark = true) { EditorScreen(fitted(), AppSettings(showHints = true), {}, {}, {}) }
    }

    @Test
    fun editorPhone() = shot("editor_phone", 412 * 2, 900 * 2, 2f) {
        Themed { EditorScreen(fitted(), AppSettings(showHints = true), {}, {}, {}) }
    }

    @Test
    fun editorPhoneDock() = shot("editor_phone_dock", 412 * 2, 900 * 2, 2f) {
        Themed { EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(idOf("Hero card")), initialDockOpen = true) }
    }

    @Test
    fun editorPhoneDockTextDark() = shot("editor_phone_dock_text_dark", 412 * 2, 900 * 2, 2f) {
        Themed(dark = true) { EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(idOf("Title"))) }
    }

    @Test
    fun editorPhoneShapes() = shot("editor_phone_shapes_ru", 412 * 2, 900 * 2, 2f, ru = true, actions = {
        // tap the Shapes button of the toolbar (4th tool)
        it.sendPointerEvent(PointerEventType.Press, Offset(412f * 2 / 2 - 30f, 900f * 2 - 120f))
        it.sendPointerEvent(PointerEventType.Release, Offset(412f * 2 / 2 - 30f, 900f * 2 - 120f))
    }) {
        Themed { EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}) }
    }

    private fun shapesDoc(): Document {
        val base = example
        val purple = 0xFF6750A4
        val pink = 0xFFFFB4AB
        fun g(type: app.maket.model.FillType, angle: Float = 90f) = app.maket.model.Fill(
            type = type, angle = angle,
            stops = listOf(app.maket.model.GradientStop(0f, purple), app.maket.model.GradientStop(1f, pink)),
        )
        val nodes = listOf(
            app.maket.model.Node("lin", app.maket.model.NodeType.RECT, "Linear", null, 0f, 0f, 160f, 120f, fills = listOf(g(app.maket.model.FillType.LINEAR)), cornerRadius = 16f),
            app.maket.model.Node("lin0", app.maket.model.NodeType.RECT, "Linear 0", null, 180f, 0f, 160f, 120f, fills = listOf(g(app.maket.model.FillType.LINEAR, 0f)), cornerRadii = listOf(0f, 40f, 0f, 40f)),
            app.maket.model.Node("rad", app.maket.model.NodeType.ELLIPSE, "Radial", null, 360f, 0f, 120f, 120f, fills = listOf(g(app.maket.model.FillType.RADIAL))),
            app.maket.model.Node("star", app.maket.model.NodeType.STAR, "Star", null, 0f, 150f, 140f, 140f, sides = 7, cornerRadius = 10f, fills = listOf(app.maket.model.Fill(purple))),
            app.maket.model.Node("poly", app.maket.model.NodeType.POLYGON, "Poly", null, 170f, 150f, 140f, 140f, sides = 6, cornerRadius = 24f, fills = listOf(app.maket.model.Fill(pink))),
            app.maket.model.Node("c1", app.maket.model.NodeType.ELLIPSE, "C1", null, 330f, 150f, 100f, 100f, fills = listOf(app.maket.model.Fill(0xFFD9D9D9))),
            app.maket.model.Node("c2", app.maket.model.NodeType.ELLIPSE, "C2", null, 390f, 210f, 100f, 100f, fills = listOf(app.maket.model.Fill(0xFFD9D9D9))),
            app.maket.model.Node(
                "pen", app.maket.model.NodeType.PATH, "Pen", null, 20f, 330f, 300f, 120f, closed = true, cornerRadius = 12f,
                fills = listOf(g(app.maket.model.FillType.LINEAR, 45f)),
                points = listOf(
                    app.maket.model.Pt(0f, 120f), app.maket.model.Pt(80f, 0f),
                    app.maket.model.Pt(200f, 60f, ix = -50f, iy = -60f, ox = 50f, oy = 60f, m = 1), app.maket.model.Pt(300f, 120f),
                ),
                strokes = listOf(app.maket.model.StrokeStyle(0xFF1D1B20, 2f)),
            ),
            app.maket.model.Node("txt", app.maket.model.NodeType.TEXT, "Text", null, 340f, 340f, 200f, 60f, text = "Grad", fontSize = 56f, fontWeight = 700, fills = listOf(g(app.maket.model.FillType.LINEAR, 0f)), strokes = listOf(app.maket.model.StrokeStyle(0xFF1D1B20, 1.5f))),
        )
        val st = EditorState(base.copy(pages = listOf(base.pages.first().copy(nodes = nodes))))
        st.selection = setOf("c1", "c2")
        st.booleanOp(app.maket.model.BoolOp.UNION)
        val u = st.selection.single()
        st.commit(st.nodes.map { if (it.id == u) it.copy(cornerRadius = 18f) else it })
        st.selection = emptySet()
        return st.document
    }

    @Test
    fun shapesAndGradients() = shot("shapes_gradients", 1200, 800, 1f) {
        Themed {
            val m = rememberTextMeasurer()
            val doc = remember { shapesDoc().withFittedTexts(m) }
            EditorScreen(doc, AppSettings(showHints = false), {}, {}, {})
        }
    }

    private fun effectsDoc(): Document {
        val base = example
        fun fx(vararg e: app.maket.model.Effect) = e.toList()
        val T = app.maket.model.EffectType.DROP_SHADOW
        val nodes = listOf(
            app.maket.model.Node("bg1", app.maket.model.NodeType.ELLIPSE, "Blob 1", null, 380f, 20f, 160f, 160f, fills = listOf(app.maket.model.Fill(0xFF6750A4))),
            app.maket.model.Node("bg2", app.maket.model.NodeType.RECT, "Blob 2", null, 470f, 90f, 140f, 120f, cornerRadius = 30f, fills = listOf(app.maket.model.Fill(0xFFFFB4AB))),
            app.maket.model.Node("glass", app.maket.model.NodeType.RECT, "Glass", null, 420f, 60f, 200f, 120f, cornerRadius = 24f,
                fills = listOf(app.maket.model.Fill(0x66FFFFFF)), strokes = listOf(app.maket.model.StrokeStyle(0x80FFFFFF, 1f, align = 1)),
                effects = fx(app.maket.model.Effect(app.maket.model.EffectType.BACKGROUND_BLUR, blur = 24f))),
            app.maket.model.Node("drop", app.maket.model.NodeType.RECT, "Drop", null, 20f, 20f, 140f, 100f, cornerRadius = 16f, fills = listOf(app.maket.model.Fill(0xFFFFFFFF)),
                effects = fx(app.maket.model.Effect(T, color = 0x40000000, y = 8f, blur = 24f, spread = 2f))),
            app.maket.model.Node("inner", app.maket.model.NodeType.RECT, "Inner", null, 200f, 20f, 140f, 100f, cornerRadius = 16f, fills = listOf(app.maket.model.Fill(0xFFEADDFF)),
                effects = fx(app.maket.model.Effect(app.maket.model.EffectType.INNER_SHADOW, color = 0x806750A4, x = 0f, y = 4f, blur = 12f))),
            app.maket.model.Node("blur", app.maket.model.NodeType.STAR, "Blurred", null, 20f, 170f, 140f, 140f, fills = listOf(app.maket.model.Fill(0xFF7D5260)),
                effects = fx(app.maket.model.Effect(app.maket.model.EffectType.LAYER_BLUR, blur = 10f))),
            app.maket.model.Node("noise", app.maket.model.NodeType.RECT, "Noise", null, 200f, 170f, 140f, 140f, cornerRadius = 70f, fills = listOf(app.maket.model.Fill(0xFFCCC2DC)),
                effects = fx(app.maket.model.Effect(app.maket.model.EffectType.NOISE, color = 0x80000000, size = 2f, density = 0.45f))),
            app.maket.model.Node("dash", app.maket.model.NodeType.RECT, "Dashed", null, 380f, 230f, 140f, 80f, cornerRadius = 12f,
                strokes = listOf(app.maket.model.StrokeStyle(0xFF6750A4, 2f, dash = 8f, gap = 6f, round = true))),
            app.maket.model.Node("mult", app.maket.model.NodeType.ELLIPSE, "Multiply", null, 560f, 230f, 100f, 100f, fills = listOf(app.maket.model.Fill(0xFF7FCFFF)), blend = app.maket.model.LayerBlend.MULTIPLY),
            app.maket.model.Node("mult2", app.maket.model.NodeType.ELLIPSE, "Base", null, 510f, 240f, 100f, 100f, fills = listOf(app.maket.model.Fill(0xFFFFD8E4))),
        )
        // base under the multiply circle must come first
        val ordered = nodes.filter { it.id != "mult" } + nodes.first { it.id == "mult" }
        return base.copy(pages = listOf(base.pages.first().copy(nodes = ordered)))
    }

    @Test
    fun effectsShowcase() = shot("effects", 1200, 800, 1f) {
        Themed { EditorScreen(effectsDoc(), AppSettings(showHints = false), {}, {}, {}) }
    }

    @Test
    fun componentsPanelPhone() = shot("components_phone", 412 * 2, 900 * 2, 2f) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun componentsPanelDarkRu() = shot("components_dark_ru", 420 * 2, 900 * 2, 2f, ru = true) {
        Themed(dark = true) {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.editor.ComponentsPanel(st, compact = false, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun effectsPanelPhone() = shot("dock_effects", 412 * 2, 900 * 2, 2f) {
        Themed {
            val doc = remember { effectsDoc() }
            val st = remember { EditorState(doc).apply { selection = setOf("drop"); dockOpen = true; dockSection = app.maket.editor.Section.EFFECTS } }
            app.maket.editor.PropertyDock(st)
        }
    }

    @Test
    fun glassPanelPhone() = shot("dock_glass", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed {
            val doc = remember {
                val d = effectsDoc()
                d.copy(pages = d.pages.map { pg -> pg.copy(nodes = pg.nodes.map { n ->
                    if (n.id == "glass") n.copy(fills = listOf(app.maket.model.Fill(0x14FFFFFF)), effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.GLASS, blur = 4f))) else n
                }) })
            }
            val st = remember { EditorState(doc).apply { selection = setOf("glass"); dockOpen = true; dockSection = app.maket.editor.Section.EFFECTS } }
            app.maket.editor.PropertyDock(st)
        }
    }

    @Test
    fun glassPanelDesktop() = shot("panel_glass", 340 * 2, 2400 * 2, 2f) {
        Themed {
            val doc = remember {
                val d = effectsDoc()
                d.copy(pages = d.pages.map { pg -> pg.copy(nodes = pg.nodes.map { n ->
                    if (n.id == "glass") n.copy(fills = listOf(app.maket.model.Fill(0x14FFFFFF)), effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.GLASS, blur = 4f))) else n
                }) })
            }
            val st = remember { EditorState(doc).apply { selection = setOf("glass") } }
            DesignPanel(st, compact = false, modifier = Modifier.fillMaxSize())
        }
    }

    /** The file's colours, the command palette, the long-press menu, 3D handles and the eyedropper. */
    @Test
    fun fileColours() = shot("file_colours_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed { val doc = fitted(); val st = remember { EditorState(doc) }; app.maket.editor.FileColorsSheet(st) {} }
    }

    @Test
    fun palette() = shot("palette_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed { val doc = fitted(); val st = remember { EditorState(doc) }; app.maket.editor.QuickActionsDialog(st, {}, {}) {} }
    }

    @Test
    fun holdMenu() = shot("hold_menu_ru", 300 * 2, 640 * 2, 2f, ru = true) {
        Themed { val doc = fitted(); val st = remember { EditorState(doc).apply { selection = setOf(idOf("Hero card")) } }; app.maket.editor.ActionMenu(st, compact = true, onDismiss = {}, onInsertImage = {}) }
    }

    @Test
    fun overflowMenu() = shot("menu_e_ru", 412 * 2, 900 * 2, 2f, ru = true, actions = {
        it.sendPointerEvent(PointerEventType.Press, Offset(744f, 80f)); it.sendPointerEvent(PointerEventType.Release, Offset(744f, 80f))
    }) { Themed(expressive = true) { EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}) } }

    @Test
    fun barSetup() = shot("bar_setup_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed(expressive = true) { val doc = fitted(); val st = remember { EditorState(doc) }; app.maket.editor.BarSetupSheet(st, AppSettings(), {}) {} }
    }

    @Test
    fun barWithMany() = shot("bar_many_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed(expressive = true) { EditorScreen(fitted(), AppSettings(showHints = false, barTools = listOf("cursor", "frame", "shapes", "text", "draw", "image", "undo", "redo", "play")), {}, {}, {}) }
    }

    @Test
    fun cornersPanel() = shot("panel_corners_ru", 412 * 2, 520 * 2, 2f, ru = true) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { selection = setOf(idOf("Hero card")); updateSelected { it.copy(cornerRadius = 48f, cornerSmoothing = 0.6f) } } }
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) { app.maket.editor.SectionBody(app.maket.editor.Section.CORNERS, st, compact = false) {} }
        }
    }

    @Test
    fun photoPanel() = shot("panel_photo_ru", 412 * 2, 1300 * 2, 2f, ru = true) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember {
                EditorState(doc).apply {
                    val b = androidx.compose.ui.graphics.ImageBitmap(64, 64)
                    androidx.compose.ui.graphics.Canvas(b).drawRect(0f, 0f, 64f, 64f, androidx.compose.ui.graphics.Paint().apply { color = androidx.compose.ui.graphics.Color(0xFF5E9E7E) })
                    insertImage(app.maket.platform.encodePng(b))
                }
            }
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) { app.maket.editor.SectionBody(app.maket.editor.Section.IMAGE, st, compact = false) {} }
        }
    }

    @Test
    fun basicIcons() = shot("library_icons_basic_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { libraryTab = 2; iconKit = 2 } }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun colourHub() = shot("color_hub_ru", 412 * 2, 760 * 2, 2f, ru = true) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.editor.ColorPickerContent(androidx.compose.ui.graphics.Color(0xFF6750A4), {}, listOf(0xFF6750A4, 0xFFEADDFF, 0xFFFFD8E4, 0xFF1D1B20, 0xFFFFFFFF, 0xFFE8DEF8), state = st, onEyedropper = {})
        }
    }

    @Test
    fun shapesOneUi() = shot("library_shapes_oneui_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { libraryTab = 1; libraryKit = 2 } }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun shapesIos() = shot("library_shapes_ios_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { libraryTab = 1; libraryKit = 1 } }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun solidPanel() = shot("panel_3d_ru", 412 * 2, 1300 * 2, 2f, ru = true) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { selection = setOf(idOf("Hero card")); updateSelected { it.copy(tiltX = 25f, tiltY = -20f, depth = 30f, bevel = 8f) }; dockSection = app.maket.editor.Section.DISTORT; dockOpen = true } }
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) { app.maket.editor.SectionBody(app.maket.editor.Section.DISTORT, st, compact = false) {} }
        }
    }

    @Test
    fun turnedIn3d() = shot("editor_3d", 412 * 2, 900 * 2, 2f) {
        Themed {
            val doc = fitted()
            val id = idOf("Hero card")
            val d = remember { doc.copy(pages = doc.pages.map { p -> p.copy(nodes = p.nodes.map { if (it.id == id) it.copy(tiltX = 35f, tiltY = -25f, depth = 40f) else it }) }) }
            EditorScreen(d, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(id))
        }
    }

    @Test
    fun eyedropperLoupe() = shot("eyedropper", 412 * 2, 900 * 2, 2f, actions = {
        it.sendPointerEvent(PointerEventType.Press, Offset(220f, 870f))
    }) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { eyedropper = {} } }
            androidx.compose.foundation.layout.Box { app.maket.editor.EditorCanvas(st, Modifier.fillMaxSize(), onCanvasFocus = {}, contextMenu = {}); app.maket.editor.EyedropperOverlay(st) {} }
        }
    }

    @Test
    fun oneUiLibrary() = shot("library_oneui", 420 * 2, 900 * 2, 2f) {
        Themed { val doc = fitted(); val st = remember { EditorState(doc).apply { libraryKit = 2 } }; app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize()) }
    }

    @Test
    fun iosLibrary() = shot("library_ios", 420 * 2, 900 * 2, 2f) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { libraryIos = true } }
            app.maket.editor.ComponentsPanel(st, compact = false, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun libraryOverview() = shot("library_all", 1800, 1400, 1f) {
        Themed {
            val m = rememberTextMeasurer()
            val doc = remember {
                val nodes = mutableListOf<app.maket.model.Node>()
                var x = 0f
                var y = 0f
                var rowH = 0f
                app.maket.editor.M3Library.forEachIndexed { i, item ->
                    if (i % 5 == 0 && i > 0) { x = 0f; y += rowH + 60f; rowH = 0f }
                    val built = item.build(androidx.compose.ui.geometry.Offset(x, y))
                    val fitted = app.maket.editor.fitTextNodes(built, m).normalized()
                    val b = app.maket.model.unionBounds(fitted.filter { r -> fitted.none { it.id == r.parentId } })!!
                    nodes += fitted
                    x += b.width + 60f
                    rowH = maxOf(rowH, b.height)
                }
                example.copy(pages = listOf(example.pages.first().copy(nodes = nodes, background = 0xFFFEF7FF)))
            }
            EditorScreen(doc, AppSettings(showHints = false), {}, {}, {})
        }
    }

    /** Every Material component stretched like a resize handle would (wider and taller): nothing should squash or drift. */
    @Test
    fun libraryStretched() = shot("library_stretched", 2400, 2000, 1f) {
        Themed {
            val m = rememberTextMeasurer()
            val doc = remember {
                val nodes = mutableListOf<app.maket.model.Node>()
                var x = 0f
                var y = 0f
                var rowH = 0f
                app.maket.editor.M3Library.forEachIndexed { i, item ->
                    if (i % 6 == 0 && i > 0) { x = 0f; y += rowH + 60f; rowH = 0f }
                    val o = androidx.compose.ui.geometry.Offset(x, y)
                    val built = app.maket.editor.fitTextNodes(item.build(o), m).normalized()
                    val root = built.first { r -> built.none { it.id == r.parentId } }
                    val nw = root.w * 1.5f + 40f
                    val box = androidx.compose.ui.geometry.Rect(root.x, root.y, root.x + nw, root.y + root.h * 1.3f + 16f)
                    // As the editor does: a component with a length setting redraws at the new width
                    val lp = item.param?.let { p -> p.props.firstOrNull { it is app.maket.editor.NumberProp && it.key == "width" }?.let { p } }
                    val start = if (lp != null) app.maket.editor.fitTextNodes(lp.build(o, item.startProps() + ("width" to "${nw.toInt()}")), m).normalized() else built
                    val r2 = start.first { r -> start.none { it.id == r.parentId } }
                    val fitted = app.maket.editor.fitTextNodes(start.resizeComponent(r2.id, androidx.compose.ui.geometry.Rect(r2.x, r2.y, r2.x + r2.w, r2.y + box.height)), m).normalized()
                    val b = app.maket.model.unionBounds(fitted.filter { r -> fitted.none { it.id == r.parentId } })!!
                    nodes += fitted
                    x += b.width + 60f
                    rowH = maxOf(rowH, b.height)
                }
                example.copy(pages = listOf(example.pages.first().copy(nodes = nodes, background = 0xFFFEF7FF)))
            }
            EditorScreen(doc, AppSettings(showHints = false), {}, {}, {})
        }
    }

    @Test
    fun shapesTab() = shot("library_shapes", 412 * 2, 900 * 2, 2f) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { libraryTab = 1 } }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun iconsTab() = shot("library_icons", 412 * 2, 900 * 2, 2f) {
        Themed(dark = true) {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { libraryTab = 2 } }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun colorPicker() = shot("color_picker", 412 * 2, 1400 * 2, 2f, ru = true) {
        Themed {
            androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
                app.maket.editor.ColorPickerContent(androidx.compose.ui.graphics.Color(0xFF6750A4), {}, listOf(0xFFFFFFFF, 0xFF1D1B20, 0xFFD0BCFF))
            }
        }
    }

    @Test
    fun componentDock() = shot("dock_component", 412 * 2, 900 * 2, 2f) {
        Themed {
            val doc = fitted()
            val st = remember {
                EditorState(doc).apply {
                    insertLibraryItem(app.maket.editor.M3Library.first { it.key == "btn-filled" })
                    dockOpen = true
                    dockSection = app.maket.editor.Section.COMPONENT
                }
            }
            app.maket.editor.PropertyDock(st)
        }
    }

    @Test
    fun arrangePanel() = shot("panel_desktop", 340 * 2, 1600 * 2, 2f) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { selection = setOf(idOf("Hero card")) } }
            DesignPanel(st, compact = false, modifier = Modifier.fillMaxSize())
        }
    }

    // ---- Russian, both designs: nothing may be cut
    @Test
    fun settingsPhoneRu() = shot("settings_phone_ru", 360 * 2, 1300 * 2, 2f, ru = true) {
        Themed { SettingsScreen(AppSettings(), {}, {}) }
    }

    @Test
    fun settingsPhoneRuExpressive() = shot("settings_phone_e_ru", 360 * 2, 1300 * 2, 2f, ru = true) {
        Themed(dark = true, expressive = true) { SettingsScreen(AppSettings(expressiveUi = true), {}, {}) }
    }

    @Test
    fun editorDockRu() = shot("editor_phone_dock_ru", 360 * 2, 800 * 2, 2f, ru = true) {
        Themed { EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(idOf("Hero card")), initialDockOpen = true) }
    }

    @Test
    fun editorDockRuExpressive() = shot("editor_phone_dock_e_ru", 360 * 2, 800 * 2, 2f, ru = true) {
        Themed(expressive = true) { EditorScreen(fitted(), AppSettings(showHints = false, expressiveUi = true), {}, {}, {}, initialSelection = setOf(idOf("Hero card")), initialDockOpen = true) }
    }

    @Test
    fun insertSheetRuExpressive() = shot("insert_sheet_e_ru", 360 * 2, 800 * 2, 2f, ru = true) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.ui.components.SheetHost { app.maket.editor.InsertSheet(st, {}, onDismiss = {}) }
        }
    }

    @Test
    fun componentsPhoneRu() = shot("components_phone_ru", 360 * 2, 800 * 2, 2f, ru = true) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.editor.ComponentsPanel(st, compact = true, onClose = {}, modifier = Modifier.fillMaxSize())
        }
    }

    @Test
    fun editorPhoneRu() = shot("editor_phone_ru", 360 * 2, 800 * 2, 2f, ru = true) {
        Themed { EditorScreen(fitted(), AppSettings(showHints = true), {}, {}, {}) }
    }

    @Test
    fun editorPhoneRuExpressive() = shot("editor_phone_e_ru", 360 * 2, 800 * 2, 2f, ru = true) {
        Themed(expressive = true) { EditorScreen(fitted(), AppSettings(showHints = true, expressiveUi = true), {}, {}, {}) }
    }

    // ---- Add sheet and layers in both designs
    @Test
    fun insertSheetM3() = shot("insert_sheet", 412 * 2, 900 * 2, 2f) {
        Themed {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.ui.components.SheetHost { app.maket.editor.InsertSheet(st, {}, onDismiss = {}) }
        }
    }

    @Test
    fun insertSheetExpressive() = shot("insert_sheet_e", 412 * 2, 900 * 2, 2f) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc) }
            app.maket.ui.components.SheetHost { app.maket.editor.InsertSheet(st, {}, onDismiss = {}) }
        }
    }

    @Test
    fun layersPanelExpressive() = shot("layers_panel_e", 360 * 2, 900 * 2, 2f) {
        Themed(expressive = true) {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { selection = setOf(idOf("Search bar")) } }
            LayersPanel(st, Modifier.fillMaxSize())
        }
    }

    @Test
    fun layersPanelDark() = shot("layers_panel_dark", 360 * 2, 900 * 2, 2f) {
        Themed(dark = true) {
            val doc = fitted()
            val st = remember { EditorState(doc).apply { selection = setOf(idOf("Search bar")) } }
            LayersPanel(st, Modifier.fillMaxSize())
        }
    }

    @Test
    fun homePhone() {
        runBlocking { Repository.save(example.copy(id = "shot-example", updatedAt = System.currentTimeMillis() - 120_000)) }
        shot("home_phone", 412 * 2, 1100 * 2, 2f) {
            Themed {
                HomeScreen(
                    docs = listOf(DocumentMeta("shot-example", example.name, System.currentTimeMillis() - 120_000), DocumentMeta("missing", "Landing page", System.currentTimeMillis() - 7_200_000)),
                    loaded = true, onOpen = {}, onCreate = {}, onOpenExample = {}, onRename = { _, _ -> }, onDuplicate = {}, onDelete = {}, settings = AppSettings(), onSettingsChange = {},
                )
            }
        }
    }

    @Test
    fun homeEmptyDarkRu() = shot("home_empty_dark_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        Themed(dark = true) {
            HomeScreen(docs = emptyList(), loaded = true, onOpen = {}, onCreate = {}, onOpenExample = {}, onRename = { _, _ -> }, onDuplicate = {}, onDelete = {}, settings = AppSettings(), onSettingsChange = {})
        }
    }

    @Test
    fun settingsPhone() = shot("settings_phone", 412 * 2, 1300 * 2, 2f) {
        Themed { SettingsScreen(AppSettings(), {}, {}) }
    }

    // ---- The same key screens in the Material 3 Expressive design
    @Test
    fun settingsPhoneExpressive() = shot("settings_phone_e", 412 * 2, 1300 * 2, 2f) {
        Themed(expressive = true) { SettingsScreen(AppSettings(expressiveUi = true), {}, {}) }
    }

    @Test
    fun editorPhoneExpressive() = shot("editor_phone_e", 412 * 2, 900 * 2, 2f) {
        Themed(expressive = true) { EditorScreen(fitted(), AppSettings(showHints = true, expressiveUi = true), {}, {}, {}) }
    }

    @Test
    fun editorPhoneDockExpressive() = shot("editor_phone_dock_e", 412 * 2, 900 * 2, 2f) {
        Themed(expressive = true) { EditorScreen(fitted(), AppSettings(showHints = false, expressiveUi = true), {}, {}, {}, initialSelection = setOf(idOf("Hero card")), initialDockOpen = true) }
    }

    @Test
    fun editorPhoneDarkExpressive() = shot("editor_phone_dark_e", 412 * 2, 900 * 2, 2f) {
        Themed(dark = true, expressive = true) { EditorScreen(fitted(), AppSettings(showHints = false, expressiveUi = true), {}, {}, {}, initialSelection = setOf(idOf("Title"))) }
    }

    @Test
    fun homePhoneExpressive() = shot("home_phone_e", 412 * 2, 1100 * 2, 2f) {
        Themed(expressive = true) {
            HomeScreen(
                docs = listOf(DocumentMeta("missing", "Landing page", System.currentTimeMillis() - 7_200_000)),
                loaded = true, onOpen = {}, onCreate = {}, onOpenExample = {}, onRename = { _, _ -> }, onDuplicate = {}, onDelete = {}, settings = AppSettings(expressiveUi = true), onSettingsChange = {},
            )
        }
    }

    /** Every library component drawn large, 12 per sheet, to review details. */
    @Test
    fun libraryGallery() {
        val items = app.maket.editor.M3Library
        items.chunked(12).forEachIndexed { page, chunk ->
            shot("gallery_${(page + 1).toString().padStart(2, '0')}", 1500, 1640, 1f) {
                Themed {
                    val m = rememberTextMeasurer()
                    val cache = remember { app.maket.editor.ImageCache() }
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                        chunk.chunked(3).forEach { row ->
                            androidx.compose.foundation.layout.Row(Modifier.weight(1f)) {
                                row.forEach { item ->
                                    val nodes = remember(item.key) { app.maket.editor.fitTextNodes(item.build(Offset.Zero), m).normalized() }
                                    androidx.compose.foundation.layout.Column(Modifier.weight(1f).fillMaxSize().padding(8.dp)) {
                                        androidx.compose.material3.Text("${item.key} · ${item.title()}", style = MaterialTheme.typography.labelLarge)
                                        androidx.compose.foundation.Canvas(
                                            Modifier.fillMaxSize().padding(top = 4.dp)
                                                .background(androidx.compose.ui.graphics.Color(0xFFFEF7FF))
                                                .border(1.dp, androidx.compose.ui.graphics.Color(0xFFE0E0E0))
                                        ) {
                                            val roots = nodes.filter { r -> nodes.none { it.id == r.parentId } }
                                            val b = app.maket.model.unionBounds(roots) ?: return@Canvas
                                            val k = minOf(2f, (size.width - 24f) / b.width, (size.height - 24f) / b.height)
                                            val tree = app.maket.editor.buildTree(nodes)
                                            val env = app.maket.editor.RenderEnv(m, emptyMap(), cache, background = androidx.compose.ui.graphics.Color(0xFFFEF7FF), pixelScale = k)
                                            translate((size.width - b.width * k) / 2f - b.left * k, (size.height - b.height * k) / 2f - b.top * k) {
                                                scale(k, k, Offset.Zero) { drawNodes(tree[null].orEmpty(), tree, env) }
                                            }
                                        }
                                    }
                                }
                                repeat(3 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun textStroke() = shot("text_stroke", 900, 420, 1f) {
        Themed {
            val m = rememberTextMeasurer()
            val cache = remember { app.maket.editor.ImageCache() }
            val nodes = remember {
                val t = app.maket.model.Node(
                    "t1", app.maket.model.NodeType.TEXT, "T", null, 30f, 40f, 840f, 300f,
                    text = "Привет КАК у тебя дела", fontSize = 96f, fontWeight = 900, autoWidth = false,
                    fills = listOf(app.maket.model.Fill(0xFFEADDFF)),
                    strokes = listOf(app.maket.model.StrokeStyle(0xFF6200EE, 6f)),
                )
                app.maket.editor.fitTextNodes(listOf(t), m)
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val tree = app.maket.editor.buildTree(nodes)
                drawNodes(nodes, tree, app.maket.editor.RenderEnv(m, emptyMap(), cache))
            }
        }
    }
}
