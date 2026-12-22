// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.maket.editor.AllLibrary
import app.maket.editor.EditorState
import app.maket.editor.FramesDrop
import app.maket.editor.MockupsDrop
import app.maket.editor.Section
import app.maket.editor.SectionBody
import app.maket.editor.insertLibraryItem
import app.maket.editor.setComponentColors
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.StrokeStyle
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.components.PropColumn
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** The property panels and the Add sheet's lists at their full height, in both looks. */
class PlayPanelsTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun shot(name: String, h: Int, dark: Boolean, expressive: Boolean, dock: Boolean = true, content: @Composable () -> Unit) {
        I18n.language = AppLanguage.RU
        val scene = ImageComposeScene(412 * 2, h * 2, Density(2f)) {
            MaketTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, expressive = expressive) {
                Surface(color = if (dock) app.maket.ui.theme.chromeColor() else MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxSize()) { content() }
            }
        }
        try {
            var t = 0L
            repeat(40) { scene.render(t).close(); t += 16_000_000L }
            Thread.sleep(200)
            repeat(40) { scene.render(t).close(); t += 16_000_000L }
            File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally { scene.close(); I18n.language = AppLanguage.EN }
    }

    private fun shape() = EditorState(Document("d", "D", listOf(Page("p", "P", listOf(
        Node("r", NodeType.RECT, "Card", null, 0f, 0f, 200f, 120f, cornerRadius = 24f, fills = listOf(Fill(0xFF6750A4), Fill(0x66FFB300)), strokes = listOf(StrokeStyle(0xFF1D1B20, 2f)), effects = listOf(Effect(EffectType.DROP_SHADOW, y = 8f, blur = 20f))),
    ))))).apply { selection = setOf("r") }

    @Test
    fun panelsLook() {
        for ((tag, dark, e) in listOf(Triple("m3", false, false), Triple("e_dark", true, true))) {
            for (s in listOf(Section.FILL, Section.STROKE, Section.EFFECTS, Section.CORNERS)) shot("prop_${s.name.lowercase()}_$tag", if (s == Section.FILL) 1100 else 900, dark, e) {
                val st = remember { shape() }
                PropColumn(cards = e) { SectionBody(s, st, compact = true) {} }
            }
            shot("prop_component_$tag", 1000, dark, e) {
                val st = remember {
                    EditorState(Document("d", "D", listOf(Page("p", "P")))).apply {
                        insertLibraryItem(AllLibrary.first { it.param != null && !it.key.startsWith("ios") && !it.key.startsWith("oui") })
                        setComponentColors(selection.toList(), "green")
                    }
                }
                PropColumn(cards = e) { SectionBody(Section.COMPONENT, st, compact = true) {} }
            }
        }
    }

    @Test
    fun listsLook() {
        for ((tag, dark, e) in listOf(Triple("m3", false, false), Triple("e", false, true))) for (open in 1..2) shot("add_list${open}_$tag", 1000, dark, e, dock = false) {
            val st = remember { EditorState(Document("d", "D", listOf(Page("p", "P")))) }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FramesDrop(open == 1, {}) {}
                MockupsDrop(st, open == 2, {}) {}
            }
        }
    }

    /** Menus, dialogs and empty places of the Expressive design, light and dark. */
    @Test
    fun expressiveLook() {
        for (dark in listOf(false, true)) {
            val t = if (dark) "dark" else "light"
            fun menu(name: String, h: Int, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) = shot("x_${name}_$t", h, dark, true) {
                app.maket.ui.components.SheetHost { androidx.compose.foundation.layout.Box(Modifier.padding(40.dp)) { app.maket.ui.components.DropdownMenu(true, {}, segmented = true, content = content) } }
            }
            menu("hold", 620) { val st = remember { shape() }; app.maket.editor.ActionMenu(st, compact = true, onDismiss = {}, onInsertImage = {}) }
            menu("hold_empty", 520) { val st = remember { shape().apply { selection = emptySet() } }; app.maket.editor.ActionMenu(st, compact = true, onDismiss = {}, onInsertImage = {}) }
            shot("x_palette_$t", 760, dark, true) { app.maket.ui.components.SheetHost { val st = remember { shape() }; app.maket.editor.QuickActionsDialog(st, {}, {}) {} } }
            shot("x_confirm_$t", 520, dark, true) { app.maket.ui.components.SheetHost { app.maket.ui.components.ConfirmDialog("Удалить файл?", "Он попадёт в корзину на 30 дней.", "Удалить", {}, {}) } }
            shot("x_rename_$t", 520, dark, true) { app.maket.ui.components.SheetHost { app.maket.ui.components.RenameDialog("Переименовать файл", "Главный экран", {}, {}) } }
            shot("x_trash_$t", 760, dark, true) { app.maket.ui.home.TrashScreen({}, {}) }
            shot("x_about_$t", 900, dark, true) { app.maket.ui.settings.AboutScreen {} }
            shot("x_nearby_$t", 760, dark, true) { app.maket.ui.components.SheetHost { app.maket.ui.home.NearbySheet({}, {}) } }
            shot("prop_export_$t", 360, dark, true) { val st = remember { shape() }; PropColumn(cards = true) { SectionBody(Section.EXPORT, st, compact = true) {} } }
            for (docs in listOf(0, 4)) shot("x_home${docs}_$t", 915, dark, true) {
                val now = app.maket.platform.nowMillis()
                val list = remember { List(docs) { app.maket.model.DocumentMeta("m$it", listOf("Приложение погоды", "Лендинг", "Иконки", "Заметки")[it], now - 3_600_000L * (it + 1)) } }
                app.maket.ui.components.SheetHost {
                    app.maket.ui.home.HomeScreen(list, true, {}, {}, {}, { _, _ -> }, {}, {}, app.maket.data.AppSettings(expressiveUi = true), {})
                }
            }
        }
    }

    /** The editor's own menus, page by page, opened by taps. */
    @Test
    fun menusByTap() {
        val taps = listOf("file" to listOf(744f to 80f, 494f to 507f), "canvas" to listOf(744f to 80f, 494f to 627f), "zoom" to listOf(314f to 1562f))
        for ((name, at) in taps) {
            I18n.language = AppLanguage.RU
            val scene = ImageComposeScene(824, 1800, Density(2f)) {
                MaketTheme(mode = ThemeMode.LIGHT, expressive = true) {
                    Surface(modifier = Modifier.fillMaxSize()) { app.maket.editor.EditorScreen(LegacyExample.document(1L), app.maket.data.AppSettings(showHints = false, expressiveUi = true), {}, {}, {}) }
                }
            }
            try {
                var t = 0L
                fun run(n: Int) = repeat(n) { scene.render(t).close(); t += 16_000_000L }
                run(30); Thread.sleep(200); run(30)
                for ((x, y) in at) {
                    val p = androidx.compose.ui.geometry.Offset(x, y)
                    scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, p); run(2)
                    scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, p); run(45)
                }
                File(out, "x_menu_$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            } finally { scene.close(); I18n.language = AppLanguage.EN }
        }
        for (dark in listOf(false, true)) {
            shot("x_resources_${if (dark) "dark" else "light"}", 915, dark, true) { app.maket.ui.home.ResourcesTab(0.dp) }
            shot("x_layers_${if (dark) "dark" else "light"}", 915, dark, true) { val st = remember { EditorState(LegacyExample.document(1L)) }; app.maket.editor.LayersPanel(st, Modifier.fillMaxSize()) }
        }
    }
}
