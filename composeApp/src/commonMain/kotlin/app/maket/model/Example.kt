// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import androidx.compose.ui.geometry.Offset
import app.maket.editor.componentFor
import app.maket.ui.tr

/**
 * The "First steps" file created on first launch and from the Example template. Page one: a sheet with things to try
 * by hand next to a small finished app that runs in Play mode. Page two: one tile per feature, made with that feature.
 * Everything is made of plain layers and library components, so any of it can be taken apart.
 */
object Example {
    private const val W = 412f
    private const val H = 917f
    private const val GAP = 80f
    private const val INK = 0xFF1D1B20
    private const val SOFT = 0xFF49454F
    private const val VIOLET = 0xFF6750A4
    private const val DEEP = 0xFF21005D
    private const val LILAC = 0xFFEADDFF

    private class Maker(val nodes: MutableList<Node> = mutableListOf()) {
        private var n = 0
        fun id() = "st" + (n++)
        fun add(x: Node): Node { nodes += x; return x }

        fun frame(name: String, x: Float, y: Float, w: Float, h: Float, parent: String? = null, fills: List<Fill> = emptyList(), r: Float = 0f, layout: AutoLayout? = null, clip: Boolean = false, effects: List<Effect> = emptyList()) =
            add(Node(id(), NodeType.FRAME, name, parent, x, y, w, h, fills = fills, cornerRadius = r, layout = layout, clip = clip, effects = effects))
        fun rect(name: String, x: Float, y: Float, w: Float, h: Float, parent: String, color: Long, r: Float = 0f) =
            add(Node(id(), NodeType.RECT, name, parent, x, y, w, h, cornerRadius = r, fills = listOf(Fill(color))))
        fun oval(name: String, x: Float, y: Float, w: Float, h: Float, parent: String, color: Long) =
            add(Node(id(), NodeType.ELLIPSE, name, parent, x, y, w, h, fills = listOf(Fill(color))))
        /** A text; with [w] it wraps in that width, without it hugs its line. */
        fun text(name: String, x: Float, y: Float, t: String, parent: String, size: Float, color: Long = INK, weight: Int = 400, w: Float = 0f, align: TextAlignment = TextAlignment.LEFT) =
            add(Node(id(), NodeType.TEXT, name, parent, x, y, if (w > 0f) w else 10f, size * 1.3f, text = t, fontSize = size, fontWeight = weight, fills = listOf(Fill(color)), autoWidth = w <= 0f, textAlign = align))
        /** A stack whose height follows its texts, so a longer translation never runs into what's below. */
        fun stack(name: String, x: Float, y: Float, w: Float, parent: String, gap: Float = 8f, fills: List<Fill> = emptyList(), r: Float = 0f, padH: Float = 0f, padV: Float = 0f, align: LayoutAlign = LayoutAlign.START) =
            frame(name, x, y, w, 10f, parent, fills, r, AutoLayout(LayoutDirection.VERTICAL, gap, padH, padV, align, hug = false, hugW = false, hugH = true))

        /** A library component with [props], live in Play mode. Returns its root's id. */
        fun part(key: String, x: Float, y: Float, parent: String, props: Map<String, String> = emptyMap()): String {
            val c = componentFor(key) ?: return parent
            val all = c.defaults + props
            val built = c.build(Offset(x, y), all)
            val root = built.first { b -> built.none { it.id == b.parentId } }
            built.forEach { add(if (it.id == root.id) it.copy(parentId = parent, libKey = c.id, libProps = all) else it) }
            return root.id
        }

        /** A landscape made of a gradient and a few circles. [tag] keeps layer names apart (same names glide between screens). */
        fun scene(tag: String, x: Float, y: Float, w: Float, h: Float, parent: String, r: Float, sky: List<Long>, sun: Long, hills: List<Long>): Node {
            val s = frame(tag, x, y, w, h, parent, listOf(Fill(sky[0], type = FillType.LINEAR, angle = 90f, stops = sky.mapIndexed { i, c -> GradientStop(i / (sky.size - 1f), c) })), r, clip = true)
            val d = minOf(w, h) * 0.34f
            oval("$tag · " + tr("Sun", "Солнце"), x + w * 0.6f, y + h * 0.16f, d, d, s.id, sun)
            val base = y + h
            oval("$tag · " + tr("Far hill", "Дальний холм"), x + w * 0.24f, base - h * 0.5f, w * 1.05f, h * 0.9f, s.id, hills[0])
            oval("$tag · " + tr("Hill", "Холм"), x - w * 0.35f, base - h * 0.38f, w * 1.1f, h * 0.8f, s.id, hills[1])
            oval("$tag · " + tr("Near hill", "Ближний холм"), x + w * 0.12f, base - h * 0.2f, w * 1.2f, h * 0.7f, s.id, hills[2])
            return s
        }
    }

    private val dusk = listOf(0xFF4F378B, 0xFFB58392, 0xFFFFD8B8)
    private val duskHills = listOf(0xFF7D5A8C, 0xFF4F378B, 0xFF2B1B57)
    private val day = listOf(0xFF8CC7F2, 0xFFE3F3FF)
    private val dayHills = listOf(0xFF9CCBB0, 0xFF5E9E7E, 0xFF2F6B52)
    private val sand = listOf(0xFFF6C38B, 0xFFFFEBD1)
    private val sandHills = listOf(0xFFE9A06B, 0xFFCC7A4C, 0xFF8F4B31)

    fun document(now: Long): Document {
        val first = startPage()
        return Document(
            id = newId(), name = tr("First steps", "Первые шаги"),
            pages = listOf(first, featuresPage()),
            createdAt = now, updatedAt = now,
        )
    }

    // ------------------------------------------------------------------ page one: try it, and a small app

    private fun startPage(): Page {
        val m = Maker()
        val x2 = W + GAP
        val y2 = H + GAP
        tryIt(m)

        // ---- Home
        val home = m.frame(tr("Home", "Главная"), x2, 0f, W, H, fills = listOf(Fill(0xFFFEF7FF)), clip = true)
        val top = m.stack(tr("Heading", "Заголовок"), x2 + 24f, 64f, 300f, home.id, gap = 4f)
        m.text(tr("Hello", "Привет"), 0f, 0f, tr("Hello, Anna", "Привет, Анна"), top.id, 16f, SOFT, w = 300f)
        m.text(tr("Title", "Заголовок"), 0f, 0f, tr("Where to this weekend?", "Куда на выходные?"), top.id, 32f, INK, 600, w = 300f)
        m.part("p-icon-button", x2 + W - 64f, 68f, home.id, mapOf("icon" to "Notifications"))
        val chips = m.frame(tr("Filters", "Фильтры"), x2 + 24f, 184f, 10f, 32f, home.id, layout = AutoLayout(LayoutDirection.HORIZONTAL, gap = 8f, paddingH = 0f, paddingV = 0f, hug = true))
        listOf(tr("Nature", "Природа") to true, tr("City", "Город") to false, tr("Sea", "Море") to false).forEach { (l, on) ->
            m.part("p-chip", x2 + 24f, 184f, chips.id, mapOf("type" to "filter", "label" to l, "selected" to "$on", "showIcon" to "false"))
        }
        val lakeTag = tr("Lake", "Озеро")
        val hero = m.scene(lakeTag, x2 + 16f, 240f, W - 32f, 288f, home.id, 32f, dusk, 0xFFFFE3C2, duskHills)
        val heroText = m.stack(tr("Lake card text", "Текст карточки"), x2 + 40f, 432f, 300f, home.id, gap = 2f)
        m.text(tr("Place", "Место"), 0f, 0f, tr("Quiet lake", "Тихое озеро"), heroText.id, 26f, 0xFFFFFFFF, 600, w = 300f)
        m.text(tr("Way", "Дорога"), 0f, 0f, tr("2 hours by train", "2 часа на поезде"), heroText.id, 15f, 0xE6FFFFFF, w = 300f)
        m.text(tr("Section", "Раздел"), x2 + 24f, 556f, tr("Close by", "Совсем рядом"), home.id, 20f, INK, 600)
        listOf(Triple(tr("Forest", "Лес"), day to dayHills, 0xFFFFF3C4), Triple(tr("Dunes", "Дюны"), sand to sandHills, 0xFFFFFFFF)).forEachIndexed { i, (name, look, sun) ->
            val cx = x2 + 16f + i * 194f
            m.scene(name, cx, 596f, 186f, 148f, home.id, 24f, look.first, sun, look.second)
            m.text("$name · " + tr("Name", "Название"), cx + 8f, 756f, name, home.id, 16f, INK, 500)
        }
        m.part("p-navbar", x2, H - 80f, home.id, mapOf("count" to "4", "selected" to "1", "width" to "412"))

        // ---- Place
        val place = m.frame(tr("Lake page", "Страница озера"), x2, y2, W, H, fills = listOf(Fill(0xFFFEF7FF)), clip = true)
        m.scene(lakeTag, x2, y2, W, 524f, place.id, 0f, dusk, 0xFFFFE3C2, duskHills)
        val back = m.part("p-icon-button", x2 + 12f, y2 + 48f, place.id, mapOf("icon" to "Close", "style" to "filled"))
        m.part("p-icon-button", x2 + W - 60f, y2 + 48f, place.id, mapOf("icon" to "Favorite", "toggle" to "true"))
        m.rect(tr("Sheet", "Лист"), x2, y2 + 484f, W, H - 484f, place.id, 0xFFFEF7FF, 32f)
        val about = m.stack(tr("About", "Описание"), x2 + 24f, y2 + 512f, W - 48f, place.id, gap = 10f)
        m.text(tr("Place", "Место"), 0f, 0f, tr("Quiet lake", "Тихое озеро"), about.id, 32f, INK, 600, w = W - 48f)
        m.text(tr("Way", "Дорога"), 0f, 0f, tr("2 hours by train", "2 часа на поезде"), about.id, 15f, VIOLET, 500, w = W - 48f)
        m.text(tr("Text", "Текст"), 0f, 0f, tr("A path around the water, a wooden pier and a small café with the best view of the sunset. Come in the evening and take a sweater.",
            "Тропа вокруг воды, деревянный пирс и маленькое кафе с лучшим видом на закат. Приезжайте к вечеру и возьмите свитер."), about.id, 16f, SOFT, w = W - 48f)
        m.text(tr("Guests label", "Подпись гостей"), x2 + 24f, y2 + 732f, tr("Remind me the day before", "Напомнить за день"), place.id, 16f, INK, 500)
        m.part("p-switch", x2 + W - 76f, y2 + 727f, place.id, mapOf("checked" to "true"))
        val book = m.frame(tr("Book button", "Кнопка «Поехали»"), x2 + 24f, y2 + H - 112f, W - 48f, 64f, place.id, listOf(Fill(VIOLET)), 32f,
            AutoLayout(LayoutDirection.HORIZONTAL, 0f, 0f, 0f, LayoutAlign.CENTER, hug = false, justify = LayoutAlign.CENTER))
        m.text(tr("Label", "Подпись"), 0f, 0f, tr("Let's go", "Поехали"), book.id, 18f, 0xFFFFFFFF, 600)

        // ---- Done
        val done = m.frame(tr("Ready", "Готово"), 0f, y2, W, H, fills = listOf(Fill(VIOLET)), clip = true)
        m.add(Node(m.id(), NodeType.STAR, tr("Badge", "Значок"), done.id, W / 2f - 92f, y2 + 196f, 184f, 184f, sides = 12, innerRatio = 0.86f, cornerRadius = 12f, fills = listOf(Fill(LILAC))))
        m.add(Node(m.id(), NodeType.PATH, tr("Tick", "Галочка"), done.id, W / 2f - 36f, y2 + 262f, 72f, 52f, points = listOf(Pt(0f, 26f), Pt(26f, 52f), Pt(72f, 0f)), strokes = listOf(StrokeStyle(DEEP, 12f, cap = 1, join = 1))))
        val msg = m.stack(tr("Message", "Сообщение"), 32f, y2 + 436f, W - 64f, done.id, gap = 12f, align = LayoutAlign.CENTER)
        m.text(tr("Title", "Заголовок"), 0f, 0f, tr("See you at the lake", "До встречи на озере"), msg.id, 32f, 0xFFFFFFFF, 600, w = W - 64f, align = TextAlignment.CENTER)
        m.text(tr("Text", "Текст"), 0f, 0f, tr("The train leaves on Saturday at 9:41", "Поезд в субботу в 9:41"), msg.id, 16f, LILAC, w = W - 64f, align = TextAlignment.CENTER)
        val again = m.frame(tr("Home button", "Кнопка «На главную»"), 24f, y2 + H - 112f, W - 48f, 64f, done.id, listOf(Fill(LILAC)), 32f,
            AutoLayout(LayoutDirection.HORIZONTAL, 0f, 0f, 0f, LayoutAlign.CENTER, hug = false, justify = LayoutAlign.CENTER))
        m.text(tr("Label", "Подпись"), 0f, 0f, tr("Back to the start", "На главную"), again.id, 18f, DEEP, 600)

        fun go(to: String, anim: ProtoAnim, dir: ProtoDir = ProtoDir.LEFT) = listOf(Reaction(ProtoTrigger.TAP, ProtoAction.NAVIGATE, target = to, anim = anim, dir = dir, easing = ProtoEasing.GENTLE))
        val links = mapOf(
            hero.id to go(place.id, ProtoAnim.SMART), heroText.id to go(place.id, ProtoAnim.SMART),
            back to listOf(Reaction(ProtoTrigger.TAP, ProtoAction.BACK)),
            book.id to go(done.id, ProtoAnim.MOVE_IN, ProtoDir.UP),
            again.id to go(home.id, ProtoAnim.DISSOLVE),
        )
        return Page(
            newId(), tr("Start here", "Начните здесь"), m.nodes.map { n -> links[n.id]?.let { n.withInteractions(it) } ?: n }.normalized(),
            flows = listOf(Flow(newId(), tr("Weekend app", "Приложение «Выходные»"), home.id)),
        )
    }

    /** The sheet with three small exercises: each card holds the very thing it talks about. */
    private fun tryIt(m: Maker) {
        val f = m.frame(tr("Try it", "Попробуйте"), 0f, 0f, W, H, fills = listOf(Fill(LILAC)), clip = true)
        val head = m.stack(tr("Heading", "Заголовок"), 24f, 56f, W - 48f, f.id, gap = 8f)
        m.text(tr("Title", "Заголовок"), 0f, 0f, tr("Touch everything here", "Здесь всё можно трогать"), head.id, 32f, DEEP, 600, w = W - 48f)
        m.text(tr("Undo", "Отмена"), 0f, 0f, tr("Went wrong? Tap with two fingers to undo.", "Что-то не так? Коснитесь двумя пальцами — отменится."), head.id, 15f, 0xFF4F378B, w = W - 48f)

        fun card(y: Float, h: Float, name: String, hint: String): Node {
            val c = m.frame(name, 16f, y, W - 32f, h, f.id, listOf(Fill(0xFFFFFFFF)), 28f)
            val s = m.stack("$name · " + tr("Text", "Текст"), 36f, y + 20f, W - 72f, c.id, gap = 2f)
            m.text(tr("Task", "Задание"), 0f, 0f, name, s.id, 20f, INK, 600, w = W - 72f)
            m.text(tr("How", "Как"), 0f, 0f, hint, s.id, 14f, SOFT, w = W - 72f)
            return c
        }
        val a = card(200f, 196f, tr("Move", "Передвиньте"), tr("Drag the circle into the ring", "Перетащите круг в кольцо"))
        m.oval(tr("Circle", "Круг"), 44f, 304f, 64f, 64f, a.id, VIOLET)
        m.add(Node(m.id(), NodeType.ELLIPSE, tr("Ring", "Кольцо"), a.id, W - 116f, 300f, 72f, 72f, strokes = listOf(StrokeStyle(0xFFB69DF8, 3f, dash = 8f, gap = 6f))))
        val b = card(412f, 196f, tr("Recolour", "Перекрасьте"), tr("Tap the star, then the colour dot below", "Нажмите на звезду, затем на кружок цвета внизу"))
        m.add(Node(m.id(), NodeType.STAR, tr("Star", "Звезда"), b.id, W / 2f - 42f, 508f, 84f, 84f, sides = 8, innerRatio = 0.62f, cornerRadius = 8f, fills = listOf(Fill(0xFFFF8A65))))
        val c = card(624f, 156f, tr("Rewrite", "Перепишите"), tr("Double-tap the words below", "Нажмите дважды на слова ниже"))
        m.text(tr("Your words", "Ваши слова"), 36f, 720f, tr("My first design", "Мой первый дизайн"), c.id, 28f, VIOLET, 600)
        val play = m.stack(tr("Run it", "Запуск"), 24f, 804f, W - 48f, f.id, gap = 2f)
        m.text(tr("Run title", "Заголовок запуска"), 0f, 0f, tr("Then run the app next door", "А потом запустите приложение рядом"), play.id, 17f, DEEP, 600, w = W - 48f)
        m.text(tr("Run hint", "Подсказка запуска"), 0f, 0f, tr("Menu ⋮ → Play. Tap the lake.", "Меню ⋮ → Запустить. Нажмите на озеро."), play.id, 15f, 0xFF4F378B, w = W - 48f)
    }

    // ------------------------------------------------------------------ page two: features

    private fun featuresPage(): Page {
        val m = Maker()
        val s = 412f
        fun tile(i: Int, name: String, hint: String, fill: Fill, ink: Long, soft: Long): Node {
            val x = (i % 2) * (s + 32f)
            val y = (i / 2) * (s + 32f)
            val f = m.frame(name, x, y, s, s, null, listOf(fill), 40f, clip = true)
            val t = m.stack("$name · " + tr("Text", "Текст"), x + 28f, y + 24f, s - 56f, f.id, gap = 4f)
            m.text(tr("Name", "Название"), 0f, 0f, name, t.id, 24f, ink, 600, w = s - 56f)
            m.text(tr("Where", "Где найти"), 0f, 0f, hint, t.id, 14f, soft, w = s - 56f)
            return f
        }
        // Real depth
        val d = tile(0, tr("Depth", "Объём"), tr("Select the card: Properties → 3D & skew", "Выберите карточку: Свойства → 3D и наклон"), Fill(0xFFE8DEF8), DEEP, 0xFF4F378B)
        m.add(Node(m.id(), NodeType.RECT, tr("3D card", "3D-карточка"), d.id, d.x + 96f, d.y + 158f, 220f, 150f, cornerRadius = 28f, tiltX = 38f, tiltY = -28f, camera = 1100f, depth = 44f, depthShade = 0.4f,
            fills = listOf(Fill(VIOLET, type = FillType.LINEAR, angle = 35f, stops = listOf(GradientStop(0f, 0xFFB69DF8), GradientStop(1f, VIOLET))))))
        // Star gradient
        val g = tile(1, tr("Star gradient", "Градиент-звезда"), tr("Select the shape: Fill → Star", "Выберите фигуру: Заливка → Звезда"), Fill(0xFF21005D), 0xFFFFFFFF, 0xFFD0BCFF)
        m.add(Node(m.id(), NodeType.ELLIPSE, tr("Star gradient", "Градиент-звезда"), g.id, g.x + 86f, g.y + 132f, 240f, 240f,
            fills = listOf(Fill(0xFFFFD8E4, type = FillType.STAR, points = 8, inner = 0.68f, roundness = 0.7f, from = Pt(0.5f, 0.5f), to = Pt(0.98f, 0.5f),
                stops = listOf(GradientStop(0f, 0xFFFFF3E0), GradientStop(0.45f, 0xFFFF8A65), GradientStop(1f, 0xFF7B3FE4))))))
        // Glass
        val v = tile(2, tr("Glass", "Стекло"), tr("Drag the glass over the hills", "Подвигайте стекло над холмами"), Fill(0xFF8CC7F2), 0xFF0B2B40, 0xFF23506B)
        m.scene(tr("Hills", "Холмы"), v.x, v.y + 112f, s, 300f, v.id, 0f, day, 0xFFFFF3C4, dayHills)
        m.add(Node(m.id(), NodeType.RECT, tr("Glass", "Стекло"), v.id, v.x + 76f, v.y + 212f, 260f, 120f, cornerRadius = 60f, fills = listOf(Fill(0x26FFFFFF)),
            effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x26000000, y = 6f, blur = 24f), Effect(EffectType.GLASS, blur = 2f, refraction = 90f, depth = 24f, dispersion = 20f))))
        // Auto layout
        val l = tile(3, tr("Auto layout", "Автолейаут"), tr("Hide or delete a row: the list closes up", "Скройте или удалите строку — список сомкнётся"), Fill(0xFFFFD8E4), 0xFF31111D, 0xFF633B48)
        val list = m.stack(tr("List", "Список"), l.x + 28f, l.y + 128f, s - 56f, l.id, gap = 8f, fills = listOf(Fill(0xFFFFFFFF)), r = 28f, padH = 12f, padV = 12f)
        listOf(0xFFFFB4C8, 0xFFFFCCD8, 0xFFFFE1E8).forEachIndexed { i, c ->
            val row = m.frame(tr("Row", "Строка") + " ${i + 1}", 0f, 0f, s - 80f, 64f, list.id, listOf(Fill(c)), 18f, AutoLayout(LayoutDirection.HORIZONTAL, 12f, 16f, 0f, LayoutAlign.CENTER, hug = false))
            m.oval(tr("Dot", "Точка"), 0f, 0f, 32f, 32f, row.id, 0xFF7D5260)
            m.text(tr("Label", "Подпись"), 0f, 0f, listOf(tr("Tea", "Чай"), tr("Book", "Книга"), tr("Blanket", "Плед"))[i], row.id, 17f, 0xFF31111D, 500)
        }
        // Kits
        val k = tile(4, tr("Ready components", "Готовые компоненты"), tr("Library: Material 3, iOS 26, One UI", "Библиотека: Material 3, iOS 26, One UI"), Fill(0xFFF2F2F6), INK, SOFT)
        m.part("p-button", k.x + 28f, k.y + 136f, k.id, mapOf("label" to tr("Material", "Material"), "size" to "m"))
        m.part("ios-toggle", k.x + 216f, k.y + 150f, k.id)
        m.part("oui-switch", k.x + 312f, k.y + 150f, k.id)
        m.part("oui-slider", k.x + 28f, k.y + 222f, k.id, mapOf("width" to "356", "value" to "60"))
        m.part("oui-tabbar", k.x + 8f, k.y + 300f, k.id, mapOf("width" to "396", "items" to tr("Home,Gallery,Favourites", "Главная,Галерея,Избранное")))
        // File colours
        val c = tile(5, tr("One palette", "Одна палитра"), tr("Page → File colours: pick another base and apply it to the whole file", "Страница → Цвета файла: выберите другую основу и примените ко всему файлу"), Fill(0xFFFEF7FF), INK, SOFT)
        listOf(VIOLET, 0xFF625B71, 0xFF7D5260, LILAC, 0xFFE8DEF8, 0xFFFFD8E4).forEachIndexed { i, col ->
            m.rect(tr("Swatch", "Образец") + " ${i + 1}", c.x + 28f + (i % 3) * 122f, c.y + 168f + (i / 3) * 110f, 112f, 100f, c.id, col, 28f)
        }
        return Page(newId(), tr("What it can do", "Возможности"), m.nodes.normalized())
    }
}
