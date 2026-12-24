// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.GradientStop
import app.maket.model.LayoutAlign
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.newId
import app.maket.ui.tr
import kotlin.math.max
import kotlin.math.min

/*
 * The second half of the One UI kit: parts of apps (chips, grids, rails, menus) and of the system (quick panel,
 * notifications, player, Now Bar, widgets, keyboard), sized after the One UI Design Kit 4.0. See OneUiLibrary.kt.
 */

private fun t(en: String, ru: String): () -> String = { tr(en, ru) }
private fun iconProps(n: Int) = (1..n).map { IconProp("icon$it", t("Icon $it", "Иконка $it")) }
private fun shown(p: LibProp, v: Map<String, String>): Boolean = p !is IconProp || p.key == "icon" || (p.key.last() - '0') <= v.olist("items").size
private val glass = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 28f))
/** Tiles of the quick panel and notifications: frosted, dark in the dark. */
private val Oui.panel get() = if (dark) 0x8C17171AL else 0xB3FCFCFFL
/** Round places for icons on those tiles. */
private val Oui.spot get() = if (dark) 0x26FFFFFFL else 0x14000000L

// ------------------------------------------------------------------ apps

val OneBigChips = oui(
    "oui-bigchips", t("One UI large chips", "Большие чипы One UI"),
    listOf(TextProp("items", t("Chips (comma separated)", "Чипы (через запятую)")), TextProp("details", t("Counts (comma separated)", "Числа (через запятую)")), NumberProp("columns", t("Columns", "Колонок"), 2f, 4f)) + iconProps(8) + widthP(200f),
    mapOf("items" to "Today,Scheduled,Starred,Places,Done,All", "details" to "3,5,1,2,8,19", "columns" to "3", "width" to "374",
        "icon1" to "ph:calendar-blank", "icon2" to "ph:clock", "icon3" to "Star", "icon4" to "ph:map-pin", "icon5" to "ph:check-circle", "icon6" to O_DOTS, "icon7" to "Bookmark", "icon8" to "ph:bell"),
    visibleIf = ::shown, accent = false,
) { v ->
    val c = v.oui()
    val w = v.owide(374f, 160f)
    val items = v.olist("items").filter { it.isNotEmpty() }.take(8).ifEmpty { listOf("Chip") }
    val counts = v.olist("details")
    val cols = v.oint("columns", 3).coerceIn(2, 4)
    val cw = (w - 13f * (cols - 1)) / cols
    val rows = (items.size + cols - 1) / cols
    val f = frame(tr("Large chips", "Большие чипы"), 0f, 0f, w, rows * 79f + (rows - 1) * 13f)
    items.forEachIndexed { i, s ->
        val q = frame("Tile", (i % cols) * (cw + 13f), (i / cols) * 92f, cw, 79f, f, fill = c.card, radius = 22f)
        oIcon(v["icon${i + 1}"], q, c.text, 24f, x = 13f, y = 15f, filled = true)
        val line = oCell("Line", 12f, 51f, cw - 24f, 20f, q, justify = LayoutAlign.START)
        oText("Label", oFit(s, cw - 53f, 13f), line, oSize(s, cw - 53f, 13f), 400, c.text, width = cw - 52f)
        oText("Count", counts.getOrNull(i).orEmpty().ifEmpty { "0" }, line, 13f, 700, c.text, width = 28f, align = TextAlignment.RIGHT)
    }
}

val OneActionPill = oui(
    "oui-actionpill", t("One UI action bar", "Панель действий One UI"), listOf(TextProp("items", t("Answers (comma separated, up to 3)", "Ответы (через запятую, до 3)")), widthP(120f)),
    mapOf("items" to "Cancel,Save", "width" to "191"), accent = false,
) { v ->
    val c = v.oui()
    val items = v.olist("items").filter { it.isNotEmpty() }.take(3).ifEmpty { listOf("OK") }
    val w = max(v.owide(191f, 100f), if (v.containsKey("_w")) 0f else items.maxOf { it.length } * 10f * items.size + 32f * items.size)
    val f = frame(tr("Action bar", "Панель действий"), 0f, 0f, w, 53f, fill = c.solid, radius = 26.5f, effects = floatShadow)
    val bw = w / items.size
    items.forEachIndexed { i, s ->
        val b = oCell("Button", i * bw + 3f, 3f, bw - 6f, 47f, f, radius = 23.5f)
        oText("Label", oFit(s, bw - 14f, 18f), b, oSize(s, bw - 14f, 18f), 600, c.text)
        if (i < items.lastIndex) rect("Divider", (i + 1) * bw - 0.5f, 19f, 1f, 15f, f, if (c.dark) 0x59FFFFFFL else 0x26000000L)
    }
}

val OneLowerBar = oui(
    "oui-lowerbar", t("One UI lower bar", "Нижняя строка One UI"), listOf(TextProp("placeholder", t("Text", "Текст")), IconProp("icon", t("Button icon", "Иконка кнопки")), widthP(160f)),
    mapOf("placeholder" to "Suggested action", "icon" to "Add", "width" to "368"), accent = false,
) { v ->
    val c = v.oui()
    val w = v.owide(368f, 140f)
    val f = frame(tr("Lower bar", "Нижняя строка"), 0f, 0f, w, 60f)
    val b = oCell("Field", 0f, 6f, w - 81f, 48f, f, fill = if (c.dark) c.control else c.card, radius = 24f, justify = LayoutAlign.START, padH = 15f)
    oText("Placeholder", oFit(v["placeholder"].orEmpty(), w - 111f, 14f), b, oSize(v["placeholder"].orEmpty(), w - 111f, 14f), 400, c.sub, width = w - 111f)
    val p = oCell("Button", w - 60f, 0f, 60f, 60f, f, fill = if (c.dark) c.control else c.card, radius = 30f)
    oIcon(v["icon"], p, c.text, 32f)
}

val OneRail = oui(
    "oui-rail", t("One UI navigation rail", "Боковая навигация One UI"),
    listOf(
        TextProp("items", t("Pages (comma separated)", "Страницы (через запятую)")), NumberProp("selected", t("Selected", "Выбрана"), 1f, 8f), ToggleProp("expanded", t("Unfolded", "Раскрыта")), ToggleProp("glass", t("Transparent", "Прозрачная")),
        NumberProp("split", t("Divider after row", "Разделитель после строки"), 0f, 7f), ToggleProp("badge", t("Dot on the menu", "Точка на меню")),
    ) + iconProps(8) + NumberProp("height", t("Height", "Высота"), 200f, 1200f),
    mapOf("items" to "Home,Downloads,Trash", "selected" to "1", "expanded" to "true", "glass" to "false", "split" to "2", "badge" to "true", "height" to "480",
        "icon1" to "Home", "icon2" to "ph:arrow-line-down", "icon3" to "Delete", "icon4" to "Star", "icon5" to "Bookmark", "icon6" to "ph:bell", "icon7" to "Person", "icon8" to "Info"),
    visibleIf = ::shown, accent = false,
) { v ->
    val c = v.oui()
    val open = v.obool("expanded")
    val glassy = v.obool("glass")
    val items = v.olist("items").filter { it.isNotEmpty() }.take(8).ifEmpty { listOf("Home") }
    val sel = v.oint("selected", 1) - 1
    val w = if (open) v["_w"]?.toFloatOrNull()?.coerceAtLeast(160f) ?: 361f else 88f
    val h = v["_h"]?.toFloatOrNull()?.coerceAtLeast(120f) ?: v.onum("height", 480f)
    val f = frame(tr("Navigation rail", "Боковая навигация"), 0f, 0f, w, h, fill = if (glassy) (if (open) c.pop else null) else if (c.dark) c.card else c.bg, radius = 28f, clip = true, effects = if (glassy && open) glass else emptyList())
    val menu = oCell("Menu", if (open) 19f else 21f, 12f, 46f, 46f, f, radius = 23f)
    oIcon("Menu", menu, c.text, 26f)
    if (open) { val g = oCell("Gear", w - 65f, 12f, 46f, 46f, f, radius = 23f); oIcon("Settings", g, c.sub, 24f) }
    if (v.obool("badge")) dot("Badge", if (open) w - 31f else 55f, 17f, 6f, f, 0xFFEF5E16L)
    val split = v.oint("split", 0)
    var y = 66f
    items.forEachIndexed { i, s ->
        val on = i == sel
        val q = oCell("Item", 17f, y, w - 34f, 50f, f, fill = if (on) (if (glassy) 0x40000000L else c.control) else null, radius = 10f, justify = LayoutAlign.START, padH = if (open) 14f else 14f, gap = 18f)
        oIcon(v["icon${i + 1}"], q, c.text, 26f, filled = on)
        if (open) oText("Label", oFit(s, w - 110f, 20f), q, oSize(s, w - 110f, 20f), 400, c.text)
        y += 66f
        if (split == i + 1 && i < items.lastIndex) {
            node(Node(newId(), NodeType.LINE, "Divider", null, 0f, 0f, w - 34f, 0f, points = listOf(app.maket.model.Pt(0f, 0f), app.maket.model.Pt(w - 34f, 0f)), strokes = listOf(StrokeStyle(0xFF9A999EL, 1.5f, dash = 1.5f, gap = 5f, cap = 0))), 17f, y + 2f, f)
            y += 20f
        }
    }
}

/** Round buttons in rows: a card of an app, or frosted glass over it (Gallery's menu). */
val OneButtonGrid = oui(
    "oui-grid", t("One UI button grid", "Сетка кнопок One UI"),
    listOf(TextProp("items", t("Buttons (comma separated, up to 8)", "Кнопки (через запятую, до 8)")), NumberProp("columns", t("Columns", "Колонок"), 2f, 5f), ChoiceProp("style", t("Style", "Стиль"), listOf("card" to t("Card", "Карточка"), "glass" to t("Glass", "Стекло")))) + iconProps(8) + widthP(200f),
    mapOf("items" to "Call,Message,Video,Mail,Map,Share", "columns" to "3", "style" to "card", "width" to "392",
        "icon1" to "Call", "icon2" to "Sms", "icon3" to "Videocam", "icon4" to "Email", "icon5" to "ph:map-pin", "icon6" to "Share", "icon7" to "Star", "icon8" to "Add"),
    visibleIf = ::shown, accent = false,
) { v ->
    val c = v.oui()
    val gl = v["style"] == "glass"
    val w = v.owide(392f, 160f)
    val items = v.olist("items").take(8).ifEmpty { listOf("Text") }
    val cols = v.oint("columns", 3).coerceIn(2, 5)
    val rows = (items.size + cols - 1) / cols
    val d = if (gl) 55f else 60f
    val rh = if (gl) 101f else 111f
    val f = frame(tr("Button grid", "Сетка кнопок"), 0f, 0f, w, rows * rh + 24f, fill = if (gl) c.pop else c.card, radius = 26f, effects = if (gl) popShadow else emptyList())
    val side = if (gl) 15f else 22f
    val cw = (w - side * 2f) / cols
    items.forEachIndexed { i, s ->
        val q = frame("Tile", side + (i % cols) * cw, 14f + (i / cols) * rh, cw, rh - 6f, f, radius = 22f, layout = oCol(if (gl) 7f else 10f, padV = if (gl) 7f else 6f, align = LayoutAlign.CENTER))
        val b = oCell("Spot", 0f, 0f, d, d, q, fill = if (gl) (if (c.dark) 0xFF17171AL else 0xFFFCFCFFL) else c.control, radius = d / 2f)
        oIcon(v["icon${i + 1}"], b, c.text, if (gl) 24f else 28f)
        if (s.isNotEmpty()) oText("Label", oFit(s, cw, 14f), q, oSize(s, cw, 14f), 400, c.text, width = cw, align = TextAlignment.CENTER)
    }
}

val OneWebMenu = oui(
    "oui-webmenu", t("One UI Internet menu", "Меню браузера One UI"),
    listOf(TextProp("title", t("Page", "Страница")), TextProp("subtitle", t("Address", "Адрес")), TextProp("items", t("Actions (comma separated, 5)", "Действия (через запятую, 5)")), TextProp("details", t("Tools (comma separated, 8)", "Инструменты (через запятую, 8)"))),
    mapOf("title" to "This page", "subtitle" to "https://noderaft.app/kit", "items" to "History,Downloads,AI,Add to,Settings", "details" to "Desktop,Add-ons,Ad block,Privacy,Dark mode,Find,Text size,Save PDF"), accent = false,
) { v ->
    val c = v.oui()
    val w = 392f
    val f = frame(tr("Internet menu", "Меню браузера"), 0f, 0f, w, 433f, fill = c.pop, radius = 34f, effects = popShadow)
    val th = oCell("Thumbnail", 24f, 24f, 50f, 50f, f, fill = 0xFFF4F4F6L, radius = 12f)
    oIcon("ph:globe", th, 0xFF848487L, 26f)
    val tx = frame("Texts", 89f, 24f, 226f, 50f, f, layout = oCol(3f, justify = LayoutAlign.CENTER))
    oText("Title", oFit(v["title"].orEmpty(), 226f, 18f), tx, oSize(v["title"].orEmpty(), 226f, 18f), 600, c.text, width = 226f)
    oText("Address", oFit(v["subtitle"].orEmpty(), 226f, 14f), tx, oSize(v["subtitle"].orEmpty(), 226f, 14f), 400, c.sub, width = 226f)
    val spot = if (c.dark) 0xFF17171AL else 0xFFFCFCFFL
    val sh = oCell("Button", 326f, 28f, 42f, 42f, f, fill = spot, radius = 13f)
    oIcon("Share", sh, c.text, 22f, filled = true)
    rect("Line", 24f, 94f, w - 48f, 1f, f, if (c.dark) 0x40FFFFFFL else 0x99FFFFFFL)
    listOf("ph:clock", "ph:arrow-line-down", "ph:sparkle", "Add", "Settings").forEachIndexed { i, ic ->
        val q = frame("Tile", 15f + i * 72.4f, 112f, 72.4f, 90f, f, radius = 20f, layout = oCol(9f, padV = 3f, align = LayoutAlign.CENTER))
        val b = oCell("Spot", 0f, 0f, 54f, 54f, q, fill = spot, radius = 27f, effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x1F000000L, y = 2f, blur = 6f)))
        oIcon(ic, b, if (i == 2) c.text else c.sub, 24f, filled = i == 2)
        oText("Label", oFit(v.olist("items").getOrNull(i).orEmpty(), 72f, 13f), q, oSize(v.olist("items").getOrNull(i).orEmpty(), 72f, 13f), 400, c.text, width = 72f, align = TextAlignment.CENTER)
    }
    val inner = frame("Tools", 16f, 216f, 360f, 202f, f, fill = if (c.dark) 0x8017171AL else 0xA6FCFCFFL, radius = 28f)
    listOf("ph:devices", "ph:puzzle-piece", "ph:prohibit", "ph:shield-check", "WbSunny", "Search", "ph:text-t", "ph:file-pdf").forEachIndexed { i, ic ->
        val q = frame("Tile", 9f + (i % 4) * 85.5f, 17f + (i / 4) * 77f, 85.5f, 60f, inner, radius = 18f, layout = oCol(8f, padV = 5f, align = LayoutAlign.CENTER))
        oIcon(ic, q, c.text, 26f, filled = i == 1 || i == 3 || i == 4)
        oText("Label", oFit(v.olist("details").getOrNull(i).orEmpty(), 84f, 13f), q, oSize(v.olist("details").getOrNull(i).orEmpty(), 84f, 13f), 400, c.text, width = 84f, align = TextAlignment.CENTER)
    }
    dot("Page", 170f, 175f, 6f, inner, c.text); dot("Page", 182f, 175f, 6f, inner, c.nav)
}

val OneAlbum = oui(
    "oui-album", t("One UI album", "Альбом One UI"), listOf(TextProp("title", t("Name", "Название")), TextProp("subtitle", t("Second line", "Вторая строка")), IconProp("icon", t("Icon", "Иконка"))),
    mapOf("title" to "Album", "subtitle" to "2008", "icon" to "ph:flower"),
) { v ->
    val w = v["_w"]?.toFloatOrNull()?.coerceAtLeast(80f) ?: 186f
    val h = v["_h"]?.toFloatOrNull()?.coerceAtLeast(90f) ?: 220f
    val f = frame(tr("Album", "Альбом"), 0f, 0f, w, h, fill = 0xFFCACACAL, radius = 26f, clip = true)
    val ic = oCell("Cover", 0f, 0f, w, h, f)
    oIcon(v["icon"], ic, 0xFFF1F1F3L, min(w, h) * 0.56f, filled = true)
    val sh = rect("Shade", 0f, h - 74f, w, 74f, f, 0xFF000000L)
    val i = nodes.indexOfFirst { it.id == sh }
    nodes[i] = nodes[i].copy(fills = listOf(Fill(type = FillType.LINEAR, angle = 90f, stops = listOf(GradientStop(0f, 0x00000000L), GradientStop(1f, 0x8C000000L)))))
    val tx = frame("Texts", 0f, h - 60f, w, 50f, f, layout = oCol(3f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
    oText("Title", oFit(v["title"].orEmpty(), w - 20f, 18f), tx, oSize(v["title"].orEmpty(), w - 20f, 18f), 500, 0xFFFFFFFFL, width = w - 20f, align = TextAlignment.CENTER)
    oText("Subtitle", oFit(v["subtitle"].orEmpty(), w - 20f, 14f), tx, oSize(v["subtitle"].orEmpty(), w - 20f, 14f), 400, 0xB3FFFFFFL, width = w - 20f, align = TextAlignment.CENTER)
}

val OneNote = oui("oui-note", t("One UI note", "Заметка One UI"), listOf(TextProp("title", t("Name", "Название")), TextProp("subtitle", t("Date", "Дата"))), mapOf("title" to "Note", "subtitle" to "28 Aug"), accent = false) { v ->
    val c = v.oui()
    val f = frame(tr("Note", "Заметка"), 0f, 0f, 117f, 223f)
    val p = frame("Paper", 0f, 0f, 117f, 165f, f, fill = 0xFFFFFFFFL, radius = 12f, clip = true)
    for (i in 0..5) rect("Line", 0f, 19f + i * 26f, 117f, 1f, p, 0xFFB9C3D6L)
    rect("Margin", 34f, 0f, 1f, 165f, p, 0xFFF0A8A0L); rect("Margin", 37f, 0f, 1f, 165f, p, 0xFFF0A8A0L)
    val tx = frame("Texts", 0f, 176f, 117f, 46f, f, layout = oCol(4f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
    oText("Title", oFit(v["title"].orEmpty(), 117f, 16f), tx, oSize(v["title"].orEmpty(), 117f, 16f), 600, c.text, width = 117f, align = TextAlignment.CENTER)
    oText("Date", oFit(v["subtitle"].orEmpty(), 117f, 14f), tx, oSize(v["subtitle"].orEmpty(), 117f, 14f), 400, c.sub, width = 117f, align = TextAlignment.CENTER)
}

// ------------------------------------------------------------------ home screen

/** Samsung's soft square: rounder than a rounded rectangle, not yet a circle. */
private fun B.squircle(name: String, x: Float, y: Float, d: Float, parent: String?, fill: Fill): String {
    val id = oCell(name, x, y, d, d, parent, radius = d * 0.36f)
    nodes[nodes.lastIndex] = nodes.last().copy(fills = listOf(fill), cornerSmoothing = 0.8f)
    return id
}

val OneAppIcon = oui("oui-appicon", t("One UI app icon", "Иконка приложения One UI"),
    listOf(IconProp("icon", t("Icon", "Иконка")), TextProp("label", t("Name", "Название")), TextProp("badges", t("Badge", "Бейдж"))), mapOf("icon" to "ph:flower", "label" to "App", "badges" to "")) { v ->
    val c = v.oui()
    val label = v["label"].orEmpty()
    val f = frame(tr("App icon", "Иконка приложения"), 0f, 0f, 88f, if (label.isBlank()) 74f else 100f)
    val ic = squircle("Tile", 7f, 0f, 74f, f, Fill(c.accent))
    oIcon(v["icon"], ic, c.white, 42f, filled = true)
    if (label.isNotBlank()) oText("Label", oFit(label, 88f, 13f), f, oSize(label, 88f, 13f), 500, c.text, width = 88f, align = TextAlignment.CENTER, y = 81f)
    val b = v["badges"].orEmpty()
    if (b.isNotBlank()) { val q = oCell("Badge", 62f, 0f, max(20f, b.length * 8f + 10f), 20f, f, fill = 0xFFEF5E16L, radius = 10f); oText("Count", b.take(3), q, 12f, 700, c.white) }
}

val OneDock = oui("oui-dock", t("One UI app dock", "Док One UI"), iconProps(4) + widthP(260f), mapOf("icon1" to "Call", "icon2" to "Sms", "icon3" to "ph:flower", "icon4" to "PhotoCamera", "width" to "398"), accent = false) { v ->
    val c = v.oui()
    val w = v.owide(398f, 240f)
    val f = frame(tr("App dock", "Док"), 0f, 0f, w, 99f, fill = c.card, radius = 28f)
    val step = (w - 34f) / 4.55f
    val ic = min(60f, step * 0.84f)
    val looks = listOf(0xFF38D07AL to 0xFF11A858L, 0xFF6C8BFFL to 0xFF2F5BF0L, 0xFFFF5FA8L to 0xFFFF7A1AL, 0xFFFF6B6BL to 0xFFE0323AL)
    for (i in 0..3) {
        val q = squircle("App", 17f + i * step, 49.5f - ic / 2f, ic, f, Fill(type = FillType.LINEAR, angle = 60f, stops = listOf(GradientStop(0f, looks[i].first), GradientStop(1f, looks[i].second))))
        oIcon(v["icon${i + 1}"], q, c.white, ic * 0.567f, filled = true)
    }
    val a = oCell("All apps", w - 58f, 26f, 47f, 47f, f, radius = 23f)
    oIcon(O_DOTS, a, c.text, 26f)
}

val OneWidget = oui("oui-widget", t("One UI widget", "Виджет One UI"),
    listOf(ChoiceProp("size", t("Size", "Размер"), listOf("2x1" to t("2 × 1", "2 × 1"), "4x1" to t("4 × 1", "4 × 1"), "2x2" to t("2 × 2", "2 × 2"), "4x2" to t("4 × 2", "4 × 2"))), IconProp("icon", t("Icon", "Иконка")), TextProp("title", t("Text", "Текст"))),
    mapOf("size" to "2x1", "icon" to "Favorite", "title" to "Text")) { v ->
    val c = v.oui()
    val sz = v["size"] ?: "2x1"
    val flat = sz.endsWith("x1")
    val w = v["_w"]?.toFloatOrNull()?.coerceAtLeast(90f) ?: when (sz) { "4x1" -> 352f; "2x2" -> 162f; "4x2" -> 346f; else -> 164f }
    val h = v["_h"]?.toFloatOrNull()?.coerceAtLeast(60f) ?: when (sz) { "2x2" -> 186f; "4x2" -> 176f; else -> 74f }
    val f = frame(tr("Widget", "Виджет"), 0f, 0f, w, h, fill = if (c.dark) 0xE6010102L else 0xE6FCFCFFL, radius = if (flat) h / 2f else 32f, layout = if (flat) oRow(12f, 10f) else oCol(10f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
    val b = oCell("Spot", 0f, 0f, if (flat) h - 20f else 60f, if (flat) h - 20f else 60f, f, fill = c.accent, radius = 40f)
    oIcon(v["icon"], b, c.white, 32f, filled = true)
    val tw = if (flat) w - h - 14f else w - 24f
    oText("Title", oFit(v["title"].orEmpty(), tw, 16f), f, oSize(v["title"].orEmpty(), tw, 16f), 500, c.text, width = tw, align = if (flat) TextAlignment.LEFT else TextAlignment.CENTER)
}

// ------------------------------------------------------------------ quick panel

val OneTile = oui("oui-tile", t("One UI quick panel tile", "Плитка шторки One UI"),
    listOf(ChoiceProp("style", t("Style", "Стиль"), listOf("toggle" to t("Toggle", "Переключатель"), "shortcut" to t("Shortcut", "Ярлык"), "round" to t("Round", "Круглая"))), ToggleProp("on", t("On", "Включено")),
        IconProp("icon", t("Icon", "Иконка")), TextProp("title", t("Title", "Заголовок")), TextProp("subtitle", t("Second line", "Вторая строка"))),
    mapOf("style" to "toggle", "on" to "true", "icon" to "Wifi", "title" to "Wi-Fi", "subtitle" to "Home"),
    visibleIf = { p, v -> when (p.key) { "title", "subtitle" -> v["style"] != "round"; "on" -> v["style"] != "shortcut"; else -> true } },
) { v ->
    val c = v.oui()
    val on = v.obool("on") && v["style"] != "shortcut"
    if (v["style"] == "round") {
        val f = oCell(tr("Toggle", "Кнопка"), 0f, 0f, 80f, 80f, null, fill = if (on) c.accent else c.panel, radius = 40f, effects = if (on) emptyList() else glass)
        oIcon(v["icon"], f, if (on) c.white else c.text, 28f, filled = true)
    } else {
        val w = v["_w"]?.toFloatOrNull()?.coerceAtLeast(120f) ?: 177f
        // One UI 9: the whole tile takes the colour when it is on, the icon stands free (no circle in a circle)
        val f = frame(tr("Tile", "Плитка"), 0f, 0f, w, 80f, fill = if (on) c.accent else c.panel, radius = 40f, stroke = if (on) null else StrokeStyle(0x14FFFFFFL, 1f, align = 1), effects = if (on) emptyList() else glass)
        val ink = if (on) c.onAccent else c.text
        val b = oCell("Spot", 16f, 14f, 44f, 52f, f)
        oIcon(v["icon"], b, ink, 30f, filled = true)
        val tw = w - 88f
        val tx = frame("Texts", 68f, 0f, tw, 80f, f, layout = oCol(2f, justify = LayoutAlign.CENTER))
        oText("Title", oFit(v["title"].orEmpty(), tw, 15f), tx, oSize(v["title"].orEmpty(), tw, 15f), 600, ink, width = tw)
        if (v["subtitle"].orEmpty().isNotBlank()) oText("Subtitle", oFit(v["subtitle"].orEmpty(), tw, 13f), tx, oSize(v["subtitle"].orEmpty(), tw, 13f), 400, if (on) (ink and 0xFFFFFFL) or 0xCC000000L else if (c.dark) 0xB3FFFFFFL else c.sub, width = tw)
    }
}

val OneQuickPanel = oui(
    "oui-quick", t("One UI icon drawer", "Панель иконок One UI"),
    listOf(TextProp("items", t("Buttons (comma separated, up to 12)", "Кнопки (через запятую, до 12)")), TextProp("on", t("On (1 = yes)", "Включены (1 = да)")), NumberProp("columns", t("Columns", "Колонок"), 2f, 6f), ToggleProp("labels", t("Labels", "Подписи")), widthP(140f)),
    mapOf("items" to "Wi-Fi,Sound,Bluetooth,Auto rotate,Flight mode,Torch,Mobile data,Power saving", "on" to "1,1,0,1,0,0,1,0", "columns" to "4", "labels" to "false", "width" to "374"),
) { v ->
    val c = v.oui()
    val w = v.owide(374f, 120f)
    val items = v.olist("items").take(12).ifEmpty { listOf("Wi-Fi") }
    val cols = v.oint("columns", 4).coerceIn(2, 6)
    val on = v.obits("on")
    val icons = mapOf("wi-fi" to "Wifi", "sound" to "Speaker", "звук" to "Speaker", "bluetooth" to "Bluetooth", "auto rotate" to "ph:device-rotate", "автоповорот" to "ph:device-rotate", "flight mode" to "ph:airplane", "авиарежим" to "ph:airplane",
        "torch" to "ph:flashlight", "фонарик" to "ph:flashlight", "mobile data" to "SwapVert", "моб. данные" to "SwapVert", "power saving" to "ph:battery-charging", "экономия" to "ph:battery-charging")
    val order = listOf("Wifi", "Speaker", "Bluetooth", "ph:device-rotate", "ph:airplane", "ph:flashlight", "SwapVert", "ph:battery-charging", "ph:map-pin", "ph:screencast", "Lock", "Alarm")
    val lab = v.obool("labels")
    val rows = (items.size + cols - 1) / cols
    val rh = if (lab) 90f else 71f
    val side = 16f
    val cw = (w - side * 2f) / cols
    val f = frame(tr("Icon drawer", "Панель иконок"), 0f, 0f, w, rows * rh + 35f, fill = c.panel, radius = 33f, stroke = StrokeStyle(0x14FFFFFFL, 1f, align = 1), effects = glass)
    items.forEachIndexed { i, s ->
        val o = on.getOrElse(i) { false }
        val tile = frame("Tile", side + (i % cols) * cw, 16f + (i / cols) * rh, cw, rh, f, layout = oCol(5f, padV = 6f, align = LayoutAlign.CENTER))
        val b = oCell("Toggle", 0f, 0f, 52f, 52f, tile, fill = if (o) c.accent else c.spot, radius = 26f)
        oIcon(icons[s.lowercase()] ?: order[i % order.size], b, if (o) c.white else c.text, 25f, filled = true)
        if (lab && s.isNotEmpty()) oText("Label", oFit(s, cw, 12f), tile, oSize(s, cw, 12f), 500, c.text, width = cw, align = TextAlignment.CENTER)
    }
    rect("Grip", w / 2f - 22f, rows * rh + 24f, 44f, 3.5f, f, if (c.dark) 0x99FFFFFFL else 0x66000000L, 1.75f)
}

val OneThings = oui("oui-things", t("One UI SmartThings", "SmartThings One UI"),
    listOf(TextProp("title", t("Title", "Заголовок")), TextProp("subtitle", t("Second line", "Вторая строка")), TextProp("on", t("On (1 = yes)", "Включены (1 = да)")), IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")), widthP(300f)),
    mapOf("title" to "SmartThings", "subtitle" to "2 on", "on" to "1,0,1", "icon1" to "ph:lightbulb", "icon2" to "ph:television", "icon3" to "ph:speaker-hifi", "width" to "374"),
) { v ->
    val c = v.oui()
    val w = v.owide(374f, 280f)
    val on = v.obits("on")
    val f = frame("SmartThings", 0f, 0f, w, 80f, fill = c.panel, radius = 40f, stroke = StrokeStyle(0x14FFFFFFL, 1f, align = 1), effects = glass)
    val l = oCell("Mark", 14f, 14f, 40f, 52f, f); oIcon(O_DOTS, l, c.text, 28f, filled = true)
    val tw = w - 250f
    val tx = frame("Texts", 58f, 0f, tw, 80f, f, layout = oCol(2f, justify = LayoutAlign.CENTER))
    oText("Title", oFit(v["title"].orEmpty(), tw, 15f), tx, oSize(v["title"].orEmpty(), tw, 15f), 600, c.text, width = tw)
    oText("Subtitle", oFit(v["subtitle"].orEmpty(), tw, 13f), tx, oSize(v["subtitle"].orEmpty(), tw, 13f), 400, if (c.dark) 0xB3FFFFFFL else c.sub, width = tw)
    for (i in 0..2) { val o = on.getOrElse(i) { false }; val b = oCell("Toggle", w - 181f + i * 58f, 15f, 50f, 50f, f, fill = if (o) c.accent else c.spot, radius = 25f); oIcon(v["icon${i + 1}"], b, if (o) c.white else c.text, 25f, filled = true) }
}

val OneSim = oui("oui-sim", t("One UI SIM manager", "Управление SIM One UI"), listOf(TextProp("items", t("For (comma separated)", "Для чего (через запятую)")), TextProp("title", t("SIM name", "Имя SIM")), TextProp("subtitle", t("Carrier", "Оператор")), widthP(260f)),
    mapOf("items" to "Calls,Messages,Data", "title" to "SIM 1", "subtitle" to "Carrier", "width" to "374"),
) { v ->
    val c = v.oui()
    val w = v.owide(374f, 240f)
    val f = frame(tr("SIM manager", "Управление SIM"), 0f, 0f, w, 80f, fill = c.panel, radius = 40f, stroke = StrokeStyle(0x14FFFFFFL, 1f, align = 1), effects = glass)
    val cw = (w - 20f) / 3f
    for (i in 0..2) {
        val q = frame("Column", 10f + i * cw, 0f, cw, 80f, f, layout = oCol(3f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
        val r = frame("Line", 0f, 0f, 10f, 16f, q, layout = oRow(6f, hug = true))
        val s = oCell("SIM", 0f, 0f, 13f, 15f, r, fill = c.accent, radius = 3f); oText("Number", "1", s, 10f, 700, c.white)
        oText("Label", oFit(v.olist("items").getOrNull(i).orEmpty(), cw - 26f, 12f), r, oSize(v.olist("items").getOrNull(i).orEmpty(), cw - 26f, 12f), 600, c.text)
        oText("Name", oFit(v["title"].orEmpty(), cw - 8f, 12f), q, oSize(v["title"].orEmpty(), cw - 8f, 12f), 600, c.text, width = cw - 8f, align = TextAlignment.CENTER)
        oText("Carrier", oFit(v["subtitle"].orEmpty(), cw - 8f, 11f), q, oSize(v["subtitle"].orEmpty(), cw - 8f, 11f), 400, if (c.dark) 0x99FFFFFFL else c.sub, width = cw - 8f, align = TextAlignment.CENTER)
        if (i < 2) rect("Divider", 10f + (i + 1) * cw, 21f, 1f, 40f, f, if (c.dark) 0x59FFFFFFL else 0x26000000L)
    }
}

// ------------------------------------------------------------------ player and notifications

val OnePlayer = oui(
    "oui-player", t("One UI media player", "Плеер One UI"),
    listOf(ChoiceProp("size", t("Size", "Размер"), listOf("large" to t("Large", "Большой"), "small" to t("2 × 2", "2 × 2"))), TextProp("title", t("Track", "Трек")), TextProp("subtitle", t("Artist", "Исполнитель")), ToggleProp("playing", t("Playing", "Играет")), ToggleProp("liked", t("Liked", "Нравится")), NumberProp("value", t("Progress", "Прогресс"), 0f, 100f, "%"), widthP(160f)),
    mapOf("size" to "large", "title" to "Night drive", "subtitle" to "", "playing" to "true", "liked" to "true", "value" to "35", "width" to "374"),
) { v ->
    val c = Oui(true, v["accent"])
    val small = v["size"] == "small"
    val w = if (small) v["_w"]?.toFloatOrNull()?.coerceAtLeast(150f) ?: 177f else v.owide(374f, 260f)
    val h = 177f
    val f = frame(tr("Media player", "Плеер"), 0f, 0f, w, h, radius = 33f, clip = true)
    // The cover, blurred over the whole card and darkened so that white stays readable
    nodes[0] = nodes[0].copy(fills = listOf(
        Fill(type = FillType.LINEAR, angle = 35f, stops = listOf(GradientStop(0f, 0xFF2B3A67L), GradientStop(0.5f, 0xFF5B3A6EL), GradientStop(1f, 0xFF8A4358L))),
        Fill(0x33000000L),
    ))
    val inset = if (small) 20f else 26f
    oIcon("ph:music-note", f, c.white, 16f, x = if (small) 20f else 26f, y = 14f, filled = true)
    if (!small) oText("Output", tr("Phone speaker", "Динамик телефона"), f, 11f, 500, 0xE6FFFFFFL, x = 45f, y = 15f)
    val out = oCell("Output button", w - inset - 26f, 6f, 32f, 32f, f, radius = 16f); oIcon("ph:broadcast", out, c.white, 18f)
    val sub = v["subtitle"].orEmpty()
    val line = v["title"].orEmpty() + if (sub.isNotBlank()) " • $sub" else ""
    val tw = w - 32f
    val fs = if (small) 15f else 17f
    oText("Title", oFit(line, tw, fs), f, oSize(line, tw, fs), 600, c.white, width = tw, align = TextAlignment.CENTER, x = 16f, y = 42f)
    val k = v.onum("value", 35f).coerceIn(0f, 100f) / 100f
    val x0 = inset; val tl = w - inset * 2f
    val px = x0 + tl * k
    val ty = 85f
    rect("Track", x0, ty - 2f, tl, 4f, f, 0x59FFFFFFL, 2f)
    // The played part breathes: three soft coloured hills on the line
    if (v.obool("playing") && tl * k > 24f) listOf(0xB3437BFFL to 0.18f, 0xB37A5AF5L to 0.42f, 0xB3FF6B8AL to 0.68f).forEachIndexed { i, (col, at) ->
        val len = tl * k
        val hill = Path().apply {
            val a = x0 + len * max(0f, at - 0.2f); val b = x0 + len * min(1f, at + 0.26f); val m = (a + b) / 2f; val top = ty - 7f - i * 2.5f
            moveTo(a, ty); cubicTo(a + (m - a) * 0.5f, ty, m - (m - a) * 0.5f, top, m, top); cubicTo(m + (b - m) * 0.5f, top, b - (b - m) * 0.5f, ty, b, ty); close()
        }
        path("Wave", 0f, 0f, f, hill, fill = col)
    }
    rect("Fill", x0, ty - 2f, max(4f, tl * k), 4f, f, c.white, 2f)
    ring("Handle", px - 8f, ty - 8f, 16f, f, StrokeStyle(c.white, 2.5f, align = 1), fill = c.accent)
    nodes[nodes.lastIndex] = nodes.last().copy(effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0xE6387AFFL, y = 0f, blur = 12f, spread = 1f)))
    val total = 204
    fun clock(s: Int) = "${(s / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    oText("Elapsed", clock((total * k).toInt()), f, 10f, 400, 0xB3FFFFFFL, x = x0, y = 95f)
    oText("Length", clock(total), f, 10f, 400, 0xB3FFFFFFL, width = 40f, align = TextAlignment.RIGHT, x = w - inset - 40f, y = 95f)
    listOf("Skip back" to "SkipPrevious", "Play" to (if (v.obool("playing")) "Pause" else "PlayArrow"), "Skip forward" to "SkipNext").forEachIndexed { i, (n, icn) ->
        val b = oCell(n, w / 2f + (i - 1) * (if (small) 51f else 57f) - 23f, 118f, 46f, 46f, f, fill = 0x2EFFFFFFL, radius = 23f)
        oIcon(icn, b, c.white, 24f, filled = true)
    }
    if (!small) {
        val s = oCell("Shuffle", w / 2f - 130f, 122f, 38f, 38f, f, radius = 19f); oIcon("Shuffle", s, c.white, 22f)
        val l = oCell("Like", w / 2f + 92f, 122f, 38f, 38f, f, radius = 19f); oIcon("Favorite", l, c.white, 22f, filled = v.obool("liked"))
    }
}

val OneNotification = oui(
    "oui-notification", t("One UI notification", "Уведомление One UI"),
    listOf(
        TextProp("title", t("Title", "Заголовок")), TextProp("message", t("Text", "Текст")), TextProp("time", t("Time", "Время")),
        IconProp("icon", t("Icon", "Иконка")), ToggleProp("expanded", t("Expanded", "Раскрыто")), TextProp("items", t("Buttons (comma separated)", "Кнопки (через запятую)")), widthP(220f),
    ),
    mapOf("title" to "Anna", "message" to "See you at 7 by the river", "time" to "9:38", "icon" to "Sms", "expanded" to "false", "items" to "Reply,Mark as read", "width" to "380"),
    visibleIf = { p, v -> p.key != "items" || v.obool("expanded") },
) { v ->
    val c = v.oui()
    val w = v.owide(380f, 200f)
    val open = v.obool("expanded")
    val btns = v.olist("items").filter { it.isNotEmpty() }.take(3)
    val hasBtns = open && btns.isNotEmpty()
    val f = frame(tr("Notification", "Уведомление"), 0f, 0f, w, if (hasBtns) 124f else 80f, fill = c.panel, radius = 40f, effects = glass)
    val ic = squircle("App icon", 14f, 14f, 52f, f, Fill(c.accent))
    oIcon(v["icon"], ic, c.white, 30f, filled = true)
    val tw = w - 75f - 58f
    val box = frame("Texts", 75f, 0f, tw, 80f, f, layout = oCol(3f, justify = LayoutAlign.CENTER))
    val hd = frame("Heading", 0f, 0f, tw, 18f, box, layout = oRow(8f))
    oText("Title", oFit(v["title"].orEmpty(), tw - 44f, 15f), hd, oSize(v["title"].orEmpty(), tw - 44f, 15f), 700, c.text)
    oText("Time", v["time"].orEmpty(), hd, 12f, 400, if (c.dark) 0xB3FFFFFFL else c.sub)
    oText("Message", oFit(v["message"].orEmpty(), tw, 14f), box, oSize(v["message"].orEmpty(), tw, 14f), 400, if (c.dark) 0xCCFFFFFFL else 0xB3000000L, width = tw)
    val ex = oCell("Expand", w - 52f, 22f, 36f, 36f, f, radius = 18f)
    oIcon(if (open) "ExpandLess" else "ExpandMore", ex, c.text, 18f)
    if (hasBtns) {
        val bw = (w - 48f) / btns.size
        btns.forEachIndexed { i, s -> val b = oCell("Button", 24f + i * bw, 78f, bw, 36f, f, radius = 18f); oText("Label", oFit(s, bw - 8f, 14f), b, oSize(s, bw - 8f, 14f), 600, c.text) }
    }
}

val OneLive = oui("oui-live", t("One UI live notification", "Живое уведомление One UI"),
    listOf(IconProp("icon", t("Icon", "Иконка")), IconProp("icon1", t("Marker", "Метка")), TextProp("title", t("Title", "Заголовок")), TextProp("subtitle", t("Second line", "Вторая строка")), TextProp("body", t("Third line", "Третья строка")), NumberProp("value", t("Progress", "Прогресс"), 0f, 100f, "%"), TextProp("items", t("Buttons (comma separated)", "Кнопки (через запятую)")), widthP(280f)),
    mapOf("icon" to "ph:map-pin", "icon1" to "ph:car-profile", "title" to "Drive 1 min (500 m)", "subtitle" to "Arrival: 8:22", "body" to "Lenina street, 12", "value" to "53", "items" to "End trip", "width" to "415"),
) { v ->
    val c = v.oui()
    val w = v.owide(415f, 260f)
    val f = frame(tr("Live notification", "Живое уведомление"), 0f, 0f, w, 180f, fill = c.panel, radius = 48f, effects = glass)
    val col = if (v["accent"] == null || v["accent"] == "blue") 0xFF0E8FB3L else c.accent
    val ic = oCell("App icon", 20f, 20f, 55f, 55f, f, fill = col, radius = 27.5f)
    oIcon(v["icon"], ic, c.white, 32f, filled = true)
    val tw = w - 87f - 24f
    val dim = if (c.dark) 0x99FFFFFFL else c.sub
    val tx = frame("Texts", 87f, 20f, tw, 72f, f, layout = oCol(4f))
    oText("Title", oFit(v["title"].orEmpty(), tw, 18f), tx, oSize(v["title"].orEmpty(), tw, 18f), 600, c.text, width = tw)
    oText("Subtitle", oFit(v["subtitle"].orEmpty(), tw, 14f), tx, oSize(v["subtitle"].orEmpty(), tw, 14f), 500, c.text, width = tw)
    if (v["body"].orEmpty().isNotBlank()) oText("Body", oFit(v["body"].orEmpty(), tw, 14f), tx, oSize(v["body"].orEmpty(), tw, 14f), 400, dim, width = tw)
    val k = v.onum("value", 53f).coerceIn(0f, 100f) / 100f
    val tl = w - 84f - 42f
    rect("Track", 84f, 111f, tl, 8f, f, if (c.dark) 0x8CFFFFFFL else 0x26000000L, 4f)
    rect("Fill", 84f, 111f, max(8f, tl * k), 8f, f, col, 4f)
    val m = oCell("Marker", 84f + tl * k - 13f, 102f, 26f, 26f, f, fill = col, radius = 13f, stroke = StrokeStyle(0xFFFFFFFFL, 2f, align = 1))
    oIcon(v["icon1"], m, c.white, 16f, filled = true)
    val btns = v.olist("items").filter { it.isNotEmpty() }.take(3)
    if (btns.isNotEmpty()) { val bw = (w - 40f) / btns.size; btns.forEachIndexed { i, s -> val b = oCell("Button", 20f + i * bw, 134f, bw, 38f, f, radius = 19f); oText("Label", oFit(s, bw - 8f, 15f), b, oSize(s, bw - 8f, 15f), 600, c.text) } }
}

val OneNowBar = oui(
    "oui-nowbar", t("One UI Now Bar", "Now Bar One UI"),
    listOf(ChoiceProp("style", t("Shows", "Показывает"), listOf("info" to t("Status", "Статус"), "media" to t("Music", "Музыку"), "timer" to t("Timer", "Таймер"), "charge" to t("Charging", "Зарядку"))), IconProp("icon", t("Icon", "Иконка")), TextProp("title", t("Title", "Заголовок")), TextProp("subtitle", t("Second line", "Вторая строка")), widthP(160f)),
    mapOf("style" to "info", "icon" to "ph:car-profile", "title" to "8 min away", "subtitle" to "Arrives 9:45–9:50", "width" to "243"),
    visibleIf = { p, v -> when (p.key) { "subtitle" -> v["style"] == "info"; "icon" -> v["style"] == "info" || v["style"] == "timer"; else -> true } },
) { v ->
    val c = Oui(true, v["accent"])
    val w = v.owide(243f, 140f)
    val style = v["style"]
    val f = frame("Now Bar", 0f, 0f, w, 63f, fill = if (style == "media") 0xFF31637AL else 0x8C5C5452L, radius = 31.5f, clip = true, effects = if (style == "media") emptyList() else glass)
    val title = v["title"].orEmpty()
    fun spot(icon: String?, col: Long) { val s = oCell("Icon", 12f, 11.5f, 40f, 40f, f, fill = col, radius = 20f); oIcon(icon, s, c.white, 24f, filled = true) }
    when (style) {
        "charge" -> {
            val pc = title.filter { it.isDigit() }.toFloatOrNull()?.coerceIn(0f, 100f) ?: 69f
            val b = rect("Charge", 0f, 0f, max(20f, w * pc / 100f), 63f, f, 0xFF35CF85L)
            val i = nodes.indexOfFirst { it.id == b }
            nodes[i] = nodes[i].copy(fills = listOf(Fill(type = FillType.LINEAR, angle = 0f, stops = listOf(GradientStop(0f, 0xFF9BE3A5L), GradientStop(0.4f, 0xFF35CF85L), GradientStop(1f, 0xFF2A93A6L)))))
            val s = oCell("Icon", 14f, 11.5f, 36f, 40f, f); oIcon("ph:lightning", s, c.white, 24f, filled = true)
            oText("Percent", "${pc.toInt()}%", f, 25f, 600, c.white, width = w, align = TextAlignment.CENTER, y = 16f)
        }
        "media" -> {
            spot("ph:music-note", 0x40FFFFFFL)
            val tw = w - 76f
            oText("Title", oFit(title, tw, 14f), f, oSize(title, tw, 14f), 600, c.white, width = tw, align = TextAlignment.CENTER, x = 60f, y = 9f)
            listOf("Skip back" to "SkipPrevious", "Play" to "Pause", "Skip forward" to "SkipNext").forEachIndexed { i, (n, ic) -> val b = oCell(n, 60f + tw / 2f + (i - 1) * 39f - 15f, 28f, 30f, 30f, f, radius = 15f); oIcon(ic, b, c.white, 20f, filled = true) }
        }
        "timer" -> {
            spot(v["icon"], 0xFF5B55C8L)
            val tw = w - 110f
            oText("Time", oFit(title, tw, 24f), f, oSize(title, tw, 24f), 500, c.white, width = tw, x = 64f, y = 16f)
            val b = oCell("Play", w - 46f, 14f, 35f, 35f, f, radius = 17f); oIcon("Pause", b, c.white, 22f, filled = true)
        }
        else -> {
            spot("ph:shopping-bag", 0xFF2FBF62L)
            val tw = w - 112f
            val tx = frame("Texts", 64f, 0f, tw, 63f, f, layout = oCol(3f, justify = LayoutAlign.CENTER))
            oText("Title", oFit(title, tw, 15f), tx, oSize(title, tw, 15f), 600, c.white, width = tw)
            if (v["subtitle"].orEmpty().isNotBlank()) oText("Subtitle", oFit(v["subtitle"].orEmpty(), tw, 12f), tx, oSize(v["subtitle"].orEmpty(), tw, 12f), 500, 0xE6FFFFFFL, width = tw)
            val e = oCell("Mark", w - 44f, 14f, 32f, 35f, f); oIcon(v["icon"], e, c.white, 22f, filled = true)
        }
    }
}

// ------------------------------------------------------------------ keyboard

val OneKeyboard = oui("oui-keyboard", t("One UI keyboard", "Клавиатура One UI"),
    listOf(ChoiceProp("layout", t("Letters", "Буквы"), listOf("en" to t("English", "Английские"), "ru" to t("Russian", "Русские"))), widthP(300f)), mapOf("layout" to "en", "width" to "412"), accent = false) { v ->
    val c = v.oui()
    val w = v.owide(412f, 300f)
    val ru = v["layout"] == "ru"
    val f = frame(tr("Keyboard", "Клавиатура"), 0f, 0f, w, 314f, fill = if (c.dark) 0xFF010102L else 0xFFF1F1F3L)
    val bar = frame("Tools", 0f, 0f, w, 51f, f, fill = c.card)
    listOf("ph:smiley", "ph:sticker", "ph:gif", "ph:microphone", "Settings").forEachIndexed { i, n ->
        val b = oCell("Tool", 18f + i * (w - 84f) / 4.55f, 7.5f, 36f, 36f, bar, fill = c.control, radius = 18f)
        oIcon(n, b, c.text, 21f)
    }
    val more = oCell("Tool", w - 45f, 7.5f, 36f, 36f, bar, radius = 18f); oIcon("MoreVert", more, c.text, 22f)
    val key = if (c.dark) 0xFF2E2E30L else 0xFFFFFFFFL
    val mod = if (c.dark) 0xFF17171AL else 0xFFC9C9CBL
    val rows = if (ru) listOf("1234567890", "йцукенгшщзх", "фывапролджэ", "ячсмитьбю") else listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
    val pad = 9f; val gap = 6f
    val cw = (w - pad * 2f - gap * 9f) / 10f
    var y = 56f
    rows.forEachIndexed { r, line ->
        val n = line.length
        val kh = if (r == 0) 36f else 44f
        val side = if (r == 3) 47f else 0f
        val kw = if (r == 3) (w - pad * 2f - side * 2f - (if (ru) 6f else 12f) * 2f - gap * (n - 1)) / n else if (n > 10) (w - pad * 2f - (gap - 1.5f) * (n - 1)) / n else cw
        val g = if (n > 10) gap - 1.5f else gap
        val start = (w - kw * n - g * (n - 1)) / 2f
        line.forEachIndexed { i, ch -> val k = oCell("Key", start + i * (kw + g), y, kw, kh, f, fill = key, radius = 7f); oText("Letter", ch.toString(), k, if (r == 0) 20f else 21f, 400, c.text) }
        if (r == 3) {
            val a = oCell("Shift", pad + 1f, y, side, kh, f, fill = mod, radius = 7f); oIcon("ph:arrow-fat-up", a, c.text, 24f)
            val b = oCell("Delete", w - pad - side - 1f, y, side, kh, f, fill = mod, radius = 7f); oIcon("ph:backspace", b, c.text, 25f)
        }
        y += kh + 10f
    }
    val sym = oCell("Symbols", pad + 1f, y, 52f, 44f, f, fill = mod, radius = 7f); oText("Label", "!#1", sym, 19f, 400, c.text)
    val comma = oCell("Key", pad + 59f, y, cw, 44f, f, fill = key, radius = 7f); oText("Letter", ",", comma, 21f, 700, c.text)
    val enter = oCell("Enter", w - pad - 53f, y, 52f, 44f, f, fill = mod, radius = 7f); oIcon("ph:arrow-elbow-down-left", enter, c.text, 25f)
    val period = oCell("Key", w - pad - 59f - cw, y, cw, 44f, f, fill = key, radius = 7f); oText("Letter", ".", period, 21f, 700, c.text)
    val sx = pad + 59f + cw + gap
    val sp = oCell("Space", sx, y, w - sx - (pad + 59f + cw + gap), 44f, f, fill = key, radius = 7f)
    oText("Label", if (ru) "Русский" else "English", sp, 14f, 400, c.text)
}
