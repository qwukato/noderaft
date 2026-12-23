// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import androidx.compose.ui.geometry.Offset
import app.maket.editor.ExpressiveShapes
import app.maket.editor.componentFor
import app.maket.platform.isDesktopPlatform
import app.maket.ui.tr

/**
 * The "First steps" file created on first launch and from the Example template. Page one: Material 3 Expressive on six
 * posters — shape, colour, type, components — and three things to try by hand. Page two: a small app in that style that
 * runs in Play mode. Page three: one tile per feature of the editor, made with that feature. Everything is made of
 * plain layers and library components, so any of it can be taken apart.
 */
object Example {
    private const val W = 412f
    private const val H = 917f
    private const val GAP = 48f
    // The Material 3 baseline roles, so "File colours" recolours the whole file at once
    private const val INK = 0xFF1D1B20
    private const val SOFT = 0xFF49454F
    private const val PAGE = 0xFFFEF7FF
    private const val LOW = 0xFFF7F2FA
    private const val HIGH = 0xFFECE6F0
    private const val VIOLET = 0xFF6750A4
    private const val DEEP = 0xFF4F378B
    private const val LILAC = 0xFFEADDFF
    private const val LIGHT = 0xFFD0BCFF
    private const val MIST = 0xFFE8DEF8
    private const val ROSE = 0xFFFFD8E4
    private const val PLUM = 0xFF7D5260
    private const val WINE = 0xFF633B48
    private const val WHITE = 0xFFFFFFFF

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
        /** One of the Material 3 Expressive shapes, [size] across. */
        fun shape(key: String, name: String, x: Float, y: Float, size: Float, parent: String, color: Long): Node {
            val b = ExpressiveShapes.first { it.key == key }.build(size)
            return add(b.copy(id = id(), name = name, parentId = parent, x = x + (size - b.w) / 2f, y = y + (size - b.h) / 2f, fills = listOf(Fill(color))))
        }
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

    private val day = listOf(0xFF8CC7F2, 0xFFE3F3FF)
    private val dayHills = listOf(0xFF9CCBB0, 0xFF5E9E7E, 0xFF2F6B52)

    fun document(now: Long): Document {
        return Document(
            id = newId(), name = tr("First steps", "Первые шаги"),
            pages = listOf(posters(), morningApp(), featuresPage()),
            createdAt = now, updatedAt = now,
        )
    }

    // ------------------------------------------------------------------ page one: Material 3 Expressive on six posters

    private fun posters(): Page {
        val m = Maker()
        fun at(i: Int) = Offset((i % 3) * (W + GAP), (i / 3) * (H + GAP))
        /** A poster with its big word and one line under it. */
        fun poster(i: Int, name: String, line: String, fill: Long, ink: Long, soft: Long, top: Float = 44f): Node {
            val o = at(i)
            val f = m.frame(name, o.x, o.y, W, H, null, listOf(Fill(fill)), 48f, clip = true)
            val s = m.stack("$name · " + tr("Text", "Текст"), o.x + 28f, o.y + top, W - 56f, f.id, gap = 6f)
            m.text(tr("Title", "Заголовок"), 0f, 0f, name, s.id, 45f, ink, 600, w = W - 56f)
            m.text(tr("Line", "Строка"), 0f, 0f, line, s.id, 16f, soft, w = W - 56f)
            return f
        }

        // ---- Cover
        run {
            val f = m.frame(tr("Hello", "Привет"), 0f, 0f, W, H, null, listOf(Fill(LILAC)), 48f, clip = true)
            m.shape("very-sunny", tr("Sun", "Солнце"), 118f, -70f, 400f, f.id, LIGHT)
            m.shape("cookie-12", tr("Cookie", "Печенье"), -72f, 176f, 300f, f.id, VIOLET)
            m.shape("clover-4", tr("Clover", "Клевер"), 214f, 330f, 164f, f.id, ROSE)
            m.shape("pill", tr("Pill", "Пилюля"), 40f, 56f, 116f, f.id, PLUM)
            m.shape("soft-burst", tr("Spark", "Искра"), 262f, 128f, 92f, f.id, WHITE)
            m.shape("heart", tr("Heart", "Сердце"), 26f, 276f, 96f, f.id, LILAC)
            val s = m.stack(tr("Greeting", "Приветствие"), 28f, 556f, W - 56f, f.id, gap = 14f)
            m.text(tr("Title", "Заголовок"), 0f, 0f, tr("Design feels alive", "Дизайн, который живёт"), s.id, 57f, DEEP, 600, w = W - 56f)
            m.text(tr("Text", "Текст"), 0f, 0f, tr("Everything here is real layers. Move it, recolour it, take it apart.", "Всё здесь — настоящие слои. Двигайте, перекрашивайте, разбирайте на части."), s.id, 18f, DEEP, w = W - 56f)
            m.text(tr("Where next", "Что дальше"), 0f, 0f, tr("Next pages: an app you can run, and what the editor can do", "Дальше на страницах — приложение, которое можно запустить, и возможности редактора"), s.id, 14f, VIOLET, 500, w = W - 56f)
        }

        // ---- Shape
        run {
            val f = poster(1, tr("Shape", "Форма"), tr("35 shapes of Material 3 Expressive wait in the library", "35 фигур Material 3 Expressive ждут в библиотеке"), PAGE, INK, SOFT)
            val o = at(1)
            val keys = listOf("sunny", "cookie-4", "flower", "pentagon", "clover-8", "arch", "gem", "cookie-7", "boom", "puffy", "fan", "ghostish")
            val tones = listOf(VIOLET, ROSE, LILAC, MIST, PLUM, LIGHT, ROSE, VIOLET, MIST, LILAC, LIGHT, PLUM)
            keys.forEachIndexed { i, k ->
                val title = ExpressiveShapes.first { it.key == k }.title()
                m.shape(k, title, o.x + 24f + (i % 3) * 126f, o.y + 212f + (i / 3) * 126f, 112f, f.id, tones[i])
            }
            val tip = m.stack(tr("Tip", "Подсказка"), o.x + 20f, o.y + 748f, W - 40f, f.id, gap = 2f, fills = listOf(Fill(LILAC)), r = 36f, padH = 24f, padV = 20f)
            m.text(tr("Tip title", "Заголовок подсказки"), 0f, 0f, tr("Tap any shape", "Нажмите на фигуру"), tip.id, 22f, DEEP, 600, w = W - 88f)
            m.text(tr("Tip text", "Текст подсказки"), 0f, 0f, if (isDesktopPlatform) tr("Colour, size and corners are on the right", "Цвет, размер и углы — справа") else tr("Colour, size and corners are in the bar below", "Цвет, размер и углы — на панели внизу"), tip.id, 15f, DEEP, w = W - 88f)
        }

        // ---- Colour: the roles as tiles
        run {
            val f = poster(2, tr("Colour", "Цвет"), tr("One base colour becomes a whole scheme", "Из одного цвета рождается вся схема"), LOW, INK, SOFT)
            val o = at(2)
            fun role(name: String, x: Float, y: Float, w: Float, h: Float, c: Long, ink: Long, r: Float = 36f) {
                val t = m.frame(name, o.x + x, o.y + y, w, h, f.id, listOf(Fill(c)), r)
                m.text(tr("Role", "Роль"), o.x + x + 20f, o.y + y + h - 44f, name, t.id, 17f, ink, 600)
            }
            role("Primary", 20f, 196f, 240f, 200f, VIOLET, WHITE)
            role("On primary", 268f, 196f, 124f, 96f, WHITE, VIOLET, 28f)
            role("Inverse", 268f, 300f, 124f, 96f, LIGHT, DEEP, 28f)
            role("Primary container", 20f, 404f, 372f, 116f, LILAC, DEEP)
            role("Secondary", 20f, 528f, 182f, 148f, MIST, 0xFF4A4458)
            role("Tertiary", 210f, 528f, 182f, 148f, ROSE, WINE)
            role("Surface", 20f, 684f, 120f, 92f, PAGE, INK, 28f)
            role("High", 148f, 684f, 118f, 92f, HIGH, INK, 28f)
            role("Text", 274f, 684f, 118f, 92f, INK, PAGE, 28f)
            val tip = m.stack(tr("Tip", "Подсказка"), o.x + 28f, o.y + 800f, W - 56f, f.id, gap = 2f)
            m.text(tr("Tip title", "Заголовок подсказки"), 0f, 0f, tr("Change them all at once", "Поменяйте все разом"), tip.id, 17f, VIOLET, 600, w = W - 56f)
            m.text(tr("Tip text", "Текст подсказки"), 0f, 0f, tr("Library → Colours → pick a base → All", "Библиотека → Цвета → основа → «Всё»"), tip.id, 15f, SOFT, w = W - 56f)
        }

        // ---- Type
        run {
            val o = at(3)
            val f = m.frame(tr("Type", "Шрифт"), o.x, o.y, W, H, null, listOf(Fill(DEEP)), 48f, clip = true)
            m.shape("cookie-9", tr("Cookie", "Печенье"), o.x + 84f, o.y - 48f, 420f, f.id, VIOLET)
            m.text(tr("Letters", "Буквы"), o.x + 24f, o.y + 56f, "Aa", f.id, 200f, LILAC, 600)
            var y = o.y + 372f
            listOf(
                Triple("Display", 57f, 600), Triple("Headline", 36f, 500), Triple("Title", 24f, 600), Triple("Body", 18f, 400), Triple("Label", 14f, 600),
            ).forEach { (n, size, w) ->
                val h = size * 1.2f
                m.text(n, o.x + 28f, y, n, f.id, size, if (size > 30f) WHITE else LILAC, w)
                m.text("$n · " + tr("size", "размер"), o.x + W - 68f, y + h - 21f, "${size.toInt()}", f.id, 14f, LIGHT, 500, w = 40f, align = TextAlignment.RIGHT)
                y += h + 22f
            }
            m.text(tr("Tip", "Подсказка"), o.x + 28f, o.y + 786f, tr("Double-tap a word to rewrite it. Add any Google font in Properties → Text.", "Нажмите дважды на слово, чтобы переписать. Любой шрифт Google — в «Свойства → Текст»."), f.id, 15f, LIGHT, w = W - 56f)
        }

        // ---- Components, live
        run {
            val f = poster(4, tr("Components", "Компоненты"), tr("Live ones: press them in Play mode", "Живые: нажимайте их в режиме запуска"), MIST, DEEP, DEEP)
            val o = at(4)
            fun card(y: Float, h: Float, name: String) = m.frame(name, o.x + 16f, o.y + y, W - 32f, h, f.id, listOf(Fill(PAGE)), 36f)
            val a = card(188f, 176f, tr("Buttons", "Кнопки"))
            m.part("p-button", o.x + 36f, o.y + 208f, a.id, mapOf("label" to tr("Start", "Начать"), "size" to "m", "showIcon" to "true", "icon" to "PlayArrow"))
            m.part("p-icon-button", o.x + 224f, o.y + 208f, a.id, mapOf("icon" to "Favorite", "size" to "m", "toggle" to "true", "selected" to "true"))
            m.part("p-fab", o.x + 312f, o.y + 208f, a.id, mapOf("icon" to "Edit", "color" to "tertiary"))
            m.part("p-button-group", o.x + 36f, o.y + 288f, a.id, mapOf("type" to "connected", "size" to "s", "count" to "3", "selected" to "1", "icons" to "true"))
            val b = card(376f, 176f, tr("Values", "Значения"))
            m.part("p-slider", o.x + 36f, o.y + 392f, b.id, mapOf("size" to "m", "showIcon" to "true", "icon" to "WbSunny", "value" to "62", "width" to "340"))
            m.part("p-progress", o.x + 36f, o.y + 472f, b.id, mapOf("wavy" to "true", "value" to "70", "thickness" to "8", "width" to "250"))
            m.part("p-switch", o.x + 324f, o.y + 484f, b.id, mapOf("checked" to "true"))
            val c = card(564f, 132f, tr("Loading", "Загрузка"))
            m.part("p-loading", o.x + 36f, o.y + 584f, c.id, mapOf("size" to "92"))
            val t = m.stack(tr("About loading", "О загрузке"), o.x + 148f, o.y + 598f, 228f, c.id, gap = 2f)
            m.text(tr("Title", "Заголовок"), 0f, 0f, tr("Loading", "Загрузка"), t.id, 22f, INK, 600, w = 228f)
            m.text(tr("Text", "Текст"), 0f, 0f, tr("One shape flows into another", "Одна фигура перетекает в другую"), t.id, 15f, SOFT, w = 228f)
            m.part("p-toolbar", o.x + 60f, o.y + 728f, f.id, mapOf("count" to "4", "selected" to "1", "fab" to "true"))
            m.text(tr("Tip", "Подсказка"), o.x + 28f, o.y + 832f, tr("Over a hundred more: M3, iOS 26, One UI", "В библиотеке их больше сотни: M3, iOS 26, One UI"), f.id, 15f, DEEP, 500, w = W - 56f)
        }

        // ---- Three things to do by hand
        run {
            val f = poster(5, tr("Try it", "Попробуйте"), if (isDesktopPlatform) tr("Went wrong? Press Ctrl+Z", "Что-то не так? Нажмите Ctrl+Z") else tr("Went wrong? Tap with two fingers to undo", "Не так? Коснитесь двумя пальцами"), ROSE, WINE, WINE)
            val o = at(5)
            fun card(y: Float, h: Float, name: String, hint: String): Node {
                val c = m.frame(name, o.x + 16f, o.y + y, W - 32f, h, f.id, listOf(Fill(PAGE)), 36f)
                val s = m.stack("$name · " + tr("Text", "Текст"), o.x + 40f, o.y + y + 20f, W - 80f, c.id, gap = 2f)
                m.text(tr("Task", "Задание"), 0f, 0f, name, s.id, 22f, INK, 600, w = W - 80f)
                m.text(tr("How", "Как"), 0f, 0f, hint, s.id, 15f, SOFT, w = W - 80f)
                return c
            }
            val a = card(212f, 212f, tr("Move", "Передвиньте"), tr("Drag the cookie into its place", "Перетащите печенье на место"))
            m.shape("cookie-9", tr("Place", "Место"), o.x + 268f, o.y + 304f, 104f, a.id, HIGH)
            m.shape("cookie-9", tr("Cookie", "Печенье"), o.x + 40f, o.y + 304f, 104f, a.id, VIOLET)
            val b = card(436f, 212f, tr("Recolour", "Перекрасьте"), if (isDesktopPlatform) tr("Click the flower and pick a fill on the right", "Нажмите на цветок и выберите заливку справа") else tr("Tap the flower, then the colour dot below", "Нажмите на цветок, затем на кружок внизу"))
            m.shape("flower", tr("Flower", "Цветок"), o.x + W / 2f - 56f, o.y + 524f, 112f, b.id, PLUM)
            val c = card(660f, 168f, tr("Rewrite", "Перепишите"), tr("Double-tap the words below", "Нажмите дважды на слова ниже"))
            m.text(tr("Your words", "Ваши слова"), o.x + 40f, o.y + 756f, tr("My first design", "Мой первый дизайн"), c.id, 32f, VIOLET, 600)
        }
        return Page(newId(), tr("Start here", "Начните здесь"), m.nodes.normalized())
    }

    // ------------------------------------------------------------------ page two: a small app that runs

    private fun morningApp(): Page {
        val m = Maker()
        val big = tr("Big shape", "Большая фигура")
        val g = 80f

        // ---- Home
        val home = m.frame(tr("Home", "Главная"), 0f, 0f, W, H, fills = listOf(Fill(PAGE)), clip = true)
        val top = m.stack(tr("Heading", "Заголовок"), 24f, 60f, 280f, home.id, gap = 0f)
        m.text(tr("Hello", "Привет"), 0f, 0f, tr("Good morning,", "Доброе утро,"), top.id, 18f, SOFT, w = 280f)
        m.text(tr("Name", "Имя"), 0f, 0f, tr("Anna", "Анна"), top.id, 45f, INK, 600, w = 280f)
        m.shape("cookie-9", tr("Photo", "Фото"), W - 88f, 68f, 64f, home.id, ROSE)
        m.text(tr("Initial", "Буква"), W - 80f, 84f, tr("A", "А"), home.id, 24f, WINE, 600, w = 48f, align = TextAlignment.CENTER)

        val sleep = m.frame(tr("Sleep", "Сон"), 16f, 164f, W - 32f, 300f, home.id, listOf(Fill(LILAC)), 44f, clip = true)
        // On the screen itself, like the timer's: Smart animate grows the one into the other
        val sleepShape = m.shape("cookie-12", big, 172f, 184f, 200f, home.id, VIOLET)
        val hours = m.text(tr("Hours", "Часы"), 172f, 256f, tr("7 h 20", "7 ч 20"), home.id, 36f, WHITE, 600, w = 200f, align = TextAlignment.CENTER)
        val st = m.stack(tr("Sleep text", "Текст про сон"), 40f, 192f, 124f, sleep.id, gap = 4f)
        m.text(tr("Title", "Заголовок"), 0f, 0f, tr("Sleep", "Сон"), st.id, 28f, DEEP, 600, w = 124f)
        m.text(tr("Text", "Текст"), 0f, 0f, tr("40 minutes more than usual", "На 40 минут дольше обычного"), st.id, 15f, DEEP, w = 124f)
        m.part("p-progress", 40f, 404f, sleep.id, mapOf("wavy" to "true", "value" to "86", "thickness" to "8", "width" to "332"))

        fun tile(x: Float, name: String, value: String, shape: String, fill: Long, ink: Long, dot: Long): Node {
            val t = m.frame(name, x, 476f, 184f, 156f, home.id, listOf(Fill(fill)), 36f, clip = true)
            m.shape(shape, name + " · " + tr("shape", "фигура"), x + 96f, 460f, 112f, t.id, dot)
            m.text(tr("Value", "Значение"), x + 20f, 552f, value, t.id, 32f, ink, 600)
            m.text(tr("Name", "Название"), x + 20f, 594f, name, t.id, 15f, ink, 500)
            return t
        }
        tile(16f, tr("Glasses of water", "Стаканов воды"), tr("5 of 8", "5 из 8"), "puffy", ROSE, WINE, 0xFFFFFFFF)
        tile(212f, tr("Steps", "Шагов"), "6 240", "sunny", MIST, 0xFF4A4458, LIGHT)

        fun row(y: Float, name: String, note: String, shape: String, r: List<Float>): Node {
            val n = m.frame(name, 16f, y, W - 32f, 76f, home.id, listOf(Fill(HIGH)), 0f)
            m.nodes[m.nodes.lastIndex] = n.copy(cornerRadii = r)
            m.shape(shape, tr("Mark", "Значок"), 32f, y + 14f, 48f, n.id, VIOLET)
            val t = m.stack("$name · " + tr("Text", "Текст"), 96f, y + 15f, 260f, n.id, gap = 0f)
            m.text(tr("Title", "Заголовок"), 0f, 0f, name, t.id, 18f, INK, 600, w = 260f)
            m.text(tr("Note", "Подпись"), 0f, 0f, note, t.id, 14f, SOFT, w = 260f)
            return n
        }
        val stretch = row(644f, tr("Stretch", "Зарядка"), tr("10 minutes · now", "10 минут · сейчас"), "clover-4", listOf(28f, 28f, 8f, 8f))
        row(723f, tr("Breakfast", "Завтрак"), tr("at half past eight", "в половине девятого"), "bun", listOf(8f, 8f, 28f, 28f))
        m.part("p-toolbar", 60f, 823f, home.id, mapOf("count" to "4", "selected" to "1", "fab" to "true", "icon1" to "Home", "icon2" to "Event", "icon3" to "BarChart", "icon4" to "Settings"))

        // ---- Timer: the same shape, grown
        val x2 = W + g
        val timer = m.frame(tr("Timer", "Таймер"), x2, 0f, W, H, fills = listOf(Fill(LILAC)), clip = true)
        val back = m.part("p-icon-button", x2 + 16f, 52f, timer.id, mapOf("icon" to "Close", "style" to "filled", "size" to "m"))
        val head = m.stack(tr("Heading", "Заголовок"), x2 + 24f, 136f, W - 48f, timer.id, gap = 2f, align = LayoutAlign.CENTER)
        m.text(tr("Title", "Заголовок"), 0f, 0f, tr("Stretch", "Зарядка"), head.id, 45f, DEEP, 600, w = W - 48f, align = TextAlignment.CENTER)
        m.text(tr("Text", "Текст"), 0f, 0f, tr("Shoulders, back, a deep breath", "Плечи, спина, глубокий вдох"), head.id, 17f, DEEP, w = W - 48f, align = TextAlignment.CENTER)
        m.shape("cookie-12", big, x2 + 26f, 256f, 360f, timer.id, VIOLET)
        m.text(tr("Time", "Время"), x2 + 26f, 384f, "10:00", timer.id, 80f, WHITE, 600, w = 360f, align = TextAlignment.CENTER)
        val pick = m.frame(tr("Length", "Длительность"), x2, 652f, W, 56f, timer.id, layout = AutoLayout(LayoutDirection.HORIZONTAL, 0f, 0f, 0f, LayoutAlign.CENTER, hug = false, justify = LayoutAlign.CENTER))
        m.part("p-button-group", x2 + 60f, 652f, pick.id, mapOf("type" to "connected", "size" to "m", "count" to "3", "selected" to "2", "labels" to tr("5 min,10 min,15 min", "5 мин,10 мин,15 мин")))
        val go = m.frame(tr("Finish button", "Кнопка «Готово»"), x2 + 24f, H - 136f, W - 48f, 96f, timer.id, listOf(Fill(VIOLET)), 48f, AutoLayout(LayoutDirection.HORIZONTAL, 0f, 0f, 0f, LayoutAlign.CENTER, hug = false, justify = LayoutAlign.CENTER))
        m.text(tr("Label", "Подпись"), 0f, 0f, tr("Done", "Готово"), go.id, 28f, WHITE, 600)

        // ---- Done
        val x3 = (W + g) * 2f
        val done = m.frame(tr("Done", "Готово"), x3, 0f, W, H, fills = listOf(Fill(ROSE)), clip = true)
        m.shape("very-sunny", tr("Rays", "Лучи"), x3 - 24f, 72f, 460f, done.id, 0xFFFFECF1)
        m.shape("cookie-12", big, x3 + 86f, 182f, 240f, done.id, PLUM)
        m.add(Node(m.id(), NodeType.PATH, tr("Tick", "Галочка"), done.id, x3 + W / 2f - 50f, 266f, 100f, 72f, points = listOf(Pt(0f, 36f), Pt(36f, 72f), Pt(100f, 0f)), strokes = listOf(StrokeStyle(WHITE, 18f, cap = 1, join = 1))))
        val msg = m.stack(tr("Message", "Сообщение"), x3 + 28f, 546f, W - 56f, done.id, gap = 8f, align = LayoutAlign.CENTER)
        m.text(tr("Title", "Заголовок"), 0f, 0f, tr("Well done!", "Отлично!"), msg.id, 57f, WINE, 600, w = W - 56f, align = TextAlignment.CENTER)
        m.text(tr("Text", "Текст"), 0f, 0f, tr("Three days in a row", "Три дня подряд"), msg.id, 18f, WINE, w = W - 56f, align = TextAlignment.CENTER)
        for (i in 0 until 7) m.shape(if (i < 3) "cookie-6" else "circle", tr("Day", "День") + " ${i + 1}", x3 + 38f + i * 48f, 684f, 40f, done.id, if (i < 3) PLUM else 0xFFFFECF1)
        val again = m.frame(tr("Home button", "Кнопка «На главную»"), x3 + 24f, H - 136f, W - 48f, 96f, done.id, listOf(Fill(PLUM)), 48f, AutoLayout(LayoutDirection.HORIZONTAL, 0f, 0f, 0f, LayoutAlign.CENTER, hug = false, justify = LayoutAlign.CENTER))
        m.text(tr("Label", "Подпись"), 0f, 0f, tr("Back home", "На главную"), again.id, 28f, WHITE, 600)

        fun open(to: String, anim: ProtoAnim, dir: ProtoDir = ProtoDir.LEFT) = listOf(Reaction(ProtoTrigger.TAP, ProtoAction.NAVIGATE, target = to, anim = anim, dir = dir, easing = ProtoEasing.GENTLE, duration = 500))
        val links = mapOf(
            sleep.id to open(timer.id, ProtoAnim.SMART), sleepShape.id to open(timer.id, ProtoAnim.SMART), hours.id to open(timer.id, ProtoAnim.SMART), stretch.id to open(timer.id, ProtoAnim.SMART),
            back to listOf(Reaction(ProtoTrigger.TAP, ProtoAction.BACK)),
            go.id to open(done.id, ProtoAnim.SMART),
            again.id to open(home.id, ProtoAnim.SMART),
        )
        return Page(
            newId(), tr("App: Morning", "Приложение «Утро»"), m.nodes.map { n -> links[n.id]?.let { n.withInteractions(it) } ?: n }.normalized(),
            flows = listOf(Flow(newId(), tr("Morning", "Утро"), home.id)),
        )
    }

    // ------------------------------------------------------------------ page three: features

    private fun featuresPage(): Page {
        val m = Maker()
        val s = 412f
        fun tile(i: Int, name: String, hint: String, fill: Fill, ink: Long, soft: Long): Node {
            val x = (i % 2) * (s + 32f)
            val y = (i / 2) * (s + 32f)
            val f = m.frame(name, x, y, s, s, null, listOf(fill), 48f, clip = true)
            val t = m.stack("$name · " + tr("Text", "Текст"), x + 28f, y + 24f, s - 56f, f.id, gap = 4f)
            m.text(tr("Name", "Название"), 0f, 0f, name, t.id, 24f, ink, 600, w = s - 56f)
            m.text(tr("Where", "Где найти"), 0f, 0f, hint, t.id, 14f, soft, w = s - 56f)
            return f
        }
        // Real depth: solids with rounded edges and light
        val d = tile(0, tr("Depth", "Объём"), tr("Select a figure: Properties → 3D & skew", "Выберите фигуру: Свойства → 3D и наклон"), Fill(LILAC), DEEP, DEEP)
        val soft = listOf(Effect(EffectType.DROP_SHADOW, color = 0x4D21005D, y = 26f, blur = 40f))
        fun solid(n: Node, tx: Float, ty: Float, depth: Float, bevel: Float) = m.nodes.set(m.nodes.indexOfFirst { it.id == n.id }, n.copy(tiltX = tx, tiltY = ty, camera = 1100f, depth = depth, bevel = bevel, gloss = 0.75f, depthShade = 0.45f, effects = soft))
        solid(m.shape("cookie-9", tr("Puffy cookie", "Пухлое печенье"), d.x + 40f, d.y + 140f, 190f, d.id, VIOLET), 18f, 24f, 62f, 26f)
        solid(m.shape("heart", tr("Puffy heart", "Пухлое сердце"), d.x + 232f, d.y + 232f, 136f, d.id, 0xFFEC6A93), 14f, -26f, 48f, 22f)
        solid(m.oval(tr("Coin", "Монета"), d.x + 262f, d.y + 118f, 84f, 84f, d.id, 0xFFFFC94D), 20f, 42f, 16f, 5f)
        // Star gradient
        val g = tile(1, tr("Star gradient", "Градиент-звезда"), tr("Select the shape: Fill → Star", "Выберите фигуру: Заливка → Звезда"), Fill(0xFF21005D), WHITE, LIGHT)
        m.add(Node(m.id(), NodeType.ELLIPSE, tr("Star gradient", "Градиент-звезда"), g.id, g.x + 86f, g.y + 132f, 240f, 240f,
            fills = listOf(Fill(0xFFFFD8E4, type = FillType.STAR, points = 8, inner = 0.68f, roundness = 0.7f, from = Pt(0.5f, 0.5f), to = Pt(0.98f, 0.5f),
                stops = listOf(GradientStop(0f, 0xFFFFF3E0), GradientStop(0.45f, 0xFFFF8A65), GradientStop(1f, 0xFF7B3FE4))))))
        // Glass
        val v = tile(2, tr("Glass", "Стекло"), tr("Drag the glass over the hills", "Подвигайте стекло над холмами"), Fill(0xFF8CC7F2), 0xFF0B2B40, 0xFF23506B)
        m.scene(tr("Hills", "Холмы"), v.x, v.y + 112f, s, 300f, v.id, 0f, day, 0xFFFFF3C4, dayHills)
        m.add(Node(m.id(), NodeType.RECT, tr("Glass", "Стекло"), v.id, v.x + 76f, v.y + 212f, 260f, 120f, cornerRadius = 60f, fills = listOf(Fill(0x26FFFFFF)),
            effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x26000000, y = 6f, blur = 24f), Effect(EffectType.GLASS, blur = 2f, refraction = 90f, depth = 24f, dispersion = 20f))))
        // Auto layout
        val l = tile(3, tr("Auto layout", "Автолейаут"), tr("Hide or delete a row: the list closes up", "Скройте или удалите строку — список сомкнётся"), Fill(ROSE), WINE, WINE)
        val list = m.stack(tr("List", "Список"), l.x + 28f, l.y + 128f, s - 56f, l.id, gap = 8f, fills = listOf(Fill(0xFFFFFFFF)), r = 28f, padH = 12f, padV = 12f)
        listOf(0xFFFFB4C8, 0xFFFFCCD8, 0xFFFFE1E8).forEachIndexed { i, c ->
            val row = m.frame(tr("Row", "Строка") + " ${i + 1}", 0f, 0f, s - 80f, 64f, list.id, listOf(Fill(c)), 18f, AutoLayout(LayoutDirection.HORIZONTAL, 12f, 16f, 0f, LayoutAlign.CENTER, hug = false))
            m.oval(tr("Dot", "Точка"), 0f, 0f, 32f, 32f, row.id, 0xFF7D5260)
            m.text(tr("Label", "Подпись"), 0f, 0f, listOf(tr("Tea", "Чай"), tr("Book", "Книга"), tr("Blanket", "Плед"))[i], row.id, 17f, 0xFF31111D, 500)
        }
        // Kits
        val k = tile(4, tr("Ready components", "Готовые компоненты"), tr("Library: Material 3, iOS 26, One UI", "Библиотека: Material 3, iOS 26, One UI"), Fill(0xFFF6F6F6), INK, SOFT)
        m.part("p-button", k.x + 28f, k.y + 136f, k.id, mapOf("label" to tr("Material", "Material"), "size" to "m"))
        m.part("ios-toggle", k.x + 216f, k.y + 150f, k.id)
        m.part("oui-switch", k.x + 312f, k.y + 150f, k.id)
        m.part("oui-slider", k.x + 28f, k.y + 222f, k.id, mapOf("width" to "356", "value" to "60"))
        m.part("oui-tabbar", k.x + 8f, k.y + 300f, k.id, mapOf("width" to "396", "icon1" to "Home", "icon2" to "Photo", "icon3" to "Favorite", "items" to tr("Home,Gallery,Favourites", "Главная,Галерея,Избранное")))
        // File colours
        val c = tile(5, tr("One palette", "Одна палитра"), tr("Library → Colours: pick another base, then All", "Библиотека → Цвета: выберите другую основу, затем «Всё»"), Fill(LOW), INK, SOFT)
        listOf("cookie-12" to VIOLET, "clover-4" to 0xFF625B71, "sunny" to PLUM, "pentagon" to LILAC, "puffy" to MIST, "flower" to ROSE).forEachIndexed { i, (k0, col) ->
            m.shape(k0, tr("Swatch", "Образец") + " ${i + 1}", c.x + 28f + (i % 3) * 122f, c.y + 150f + (i / 3) * 122f, 112f, c.id, col)
        }
        return Page(newId(), tr("What it can do", "Возможности"), m.nodes.normalized())
    }
}
