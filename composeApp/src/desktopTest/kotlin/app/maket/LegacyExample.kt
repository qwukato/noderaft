// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.model.*

import app.maket.ui.tr

/** The first example file, kept as a fixture: many tests look its layers up by name. */
object LegacyExample {
    fun document(now: Long): Document {
        val nodes = mutableListOf<Node>()
        var counter = 0
        fun id() = "ex" + (counter++)

        fun rect(parent: String, name: String, x: Float, y: Float, w: Float, h: Float, color: Long, r: Float = 0f) =
            Node(id(), NodeType.RECT, name, parent, x, y, w, h, cornerRadius = r, fills = listOf(Fill(color))).also { nodes += it }

        fun ellipse(parent: String, name: String, x: Float, y: Float, d: Float, color: Long) =
            Node(id(), NodeType.ELLIPSE, name, parent, x, y, d, d, fills = listOf(Fill(color))).also { nodes += it }

        fun text(parent: String, name: String, x: Float, y: Float, t: String, size: Float, color: Long, weight: Int = 400, w: Float = 0f) =
            Node(
                id(), NodeType.TEXT, name, parent, x, y, if (w > 0f) w else 10f, size * 1.3f,
                text = t, fontSize = size, fontWeight = weight, fills = listOf(Fill(color)), autoWidth = w <= 0f,
            ).also { nodes += it }

        // ---------- Frame 1: Home screen
        val home = Node(id(), NodeType.FRAME, tr("Home", "Главная"), null, 0f, 0f, 412f, 917f, fills = listOf(Fill(0xFFFEF7FF)))
        nodes += home
        val h = home.id
        text(h, tr("Title", "Заголовок"), 24f, 72f, tr("Good morning", "Доброе утро"), 32f, 0xFF1D1B20)
        ellipse(h, tr("Avatar", "Аватар"), 348f, 72f, 40f, 0xFFEADDFF)
        rect(h, tr("Search bar", "Поиск"), 16f, 140f, 380f, 56f, 0xFFECE6F0, 28f)
        text(h, tr("Search hint", "Подсказка поиска"), 64f, 157f, tr("Search projects", "Поиск проектов"), 16f, 0xFF49454F)
        ellipse(h, tr("Search icon", "Иконка"), 30f, 158f, 20f, 0xFFCAC4D0)

        val chips = Node(
            id(), NodeType.FRAME, tr("Chips", "Чипы"), h, 16f, 216f, 10f, 32f,
            layout = AutoLayout(LayoutDirection.HORIZONTAL, gap = 8f, paddingH = 0f, paddingV = 0f, hug = true),
        )
        nodes += chips
        listOf(tr("All", "Все") to true, tr("Design", "Дизайн") to false, tr("Mobile", "Мобайл") to false, tr("Web", "Веб") to false).forEach { (label, on) ->
            val chip = Node(
                id(), NodeType.FRAME, tr("Chip", "Чип") + " · " + label, chips.id, 0f, 0f, 10f, 32f, cornerRadius = 8f,
                fills = listOf(Fill(if (on) 0xFFE8DEF8 else 0xFFFEF7FF)),
                strokes = if (on) emptyList() else listOf(StrokeStyle(0xFFCAC4D0, 1f)),
                layout = AutoLayout(LayoutDirection.HORIZONTAL, gap = 0f, paddingH = 16f, paddingV = 6f, hug = true),
            )
            nodes += chip
            text(chip.id, label, 0f, 0f, label, 14f, if (on) 0xFF1D192B else 0xFF49454F, 500)
        }

        rect(h, tr("Hero card", "Карточка"), 16f, 272f, 380f, 196f, 0xFFEADDFF, 28f).let { card ->
            nodes[nodes.indexOf(card)] = card.copy(shadow = Shadow(0x1F000000, 0f, 2f, 8f))
        }
        text(h, tr("Card title", "Заголовок карточки"), 40f, 300f, tr("Design system", "Дизайн-система"), 24f, 0xFF21005D, 500)
        text(h, tr("Card body", "Текст карточки"), 40f, 338f, tr("Colors, type and components\nin one place", "Цвета, шрифты и компоненты\nв одном месте"), 14f, 0xFF4F378B)
        val openButton = rect(h, tr("Button", "Кнопка"), 40f, 404f, 112f, 40f, 0xFF6750A4, 20f)
        text(h, tr("Button label", "Надпись кнопки"), 70f, 414f, tr("Open", "Открыть"), 14f, 0xFFFFFFFF, 500)
        Node(id(), NodeType.STAR, tr("Sparkle", "Звезда"), h, 300f, 380f, 64f, 64f, sides = 8, innerRatio = 0.55f, fills = listOf(Fill(0xFF7D5260))).also { nodes += it }

        text(h, tr("Section title", "Раздел"), 24f, 496f, tr("Recent", "Недавние"), 16f, 0xFF1D1B20, 500)
        val list = Node(
            id(), NodeType.FRAME, tr("List", "Список"), h, 16f, 528f, 380f, 10f, cornerRadius = 24f,
            fills = listOf(Fill(0xFFF7F2FA)),
            layout = AutoLayout(LayoutDirection.VERTICAL, gap = 4f, paddingH = 8f, paddingV = 8f, hug = true),
        )
        nodes += list
        listOf(0xFFFFD8E4, 0xFFE8DEF8, 0xFFEADDFF).forEachIndexed { i, c ->
            rect(list.id, tr("Row", "Строка") + " ${i + 1}", 0f, 0f, 364f, 64f, if (i == 0) 0xFFFFFFFF else 0xFFF7F2FA, 16f)
            nodes.last().let { row -> nodes[nodes.size - 1] = row.copy(fills = listOf(Fill(c))) }
        }

        rect(h, tr("Navigation bar", "Навигация"), 0f, 837f, 412f, 80f, 0xFFF3EDF7)
        rect(h, tr("Active indicator", "Индикатор"), 40f, 849f, 64f, 32f, 0xFFE8DEF8, 16f)
        listOf(60f, 152f, 244f, 336f).forEach { x -> ellipse(h, tr("Icon", "Иконка"), x + 2f, 855f, 20f, if (x == 60f) 0xFF4A4458 else 0xFF79747E) }
        rect(h, "FAB", 324f, 753f, 64f, 64f, 0xFFEADDFF, 16f).let { fab ->
            nodes[nodes.indexOf(fab)] = fab.copy(shadow = Shadow(0x33000000, 0f, 3f, 8f))
        }

        // ---------- Frame 2: Profile
        val profile = Node(id(), NodeType.FRAME, tr("Profile", "Профиль"), null, 492f, 0f, 412f, 917f, fills = listOf(Fill(0xFFFFFFFF)))
        nodes += profile
        val p = profile.id
        val cover = rect(p, tr("Cover", "Обложка"), 492f, 0f, 412f, 220f, 0xFFE8DEF8)
        ellipse(p, tr("Photo", "Фото"), 492f + 146f, 150f, 120f, 0xFFD0BCFF)
        text(p, tr("Name", "Имя"), 492f + 56f, 290f, tr("Anna Smirnova", "Анна Смирнова"), 24f, 0xFF1D1B20, 500, w = 300f).let { n ->
            nodes[nodes.indexOf(n)] = n.copy(textAlign = TextAlignment.CENTER)
        }
        text(p, tr("Role", "Роль"), 492f + 56f, 326f, tr("Product designer", "Продуктовый дизайнер"), 14f, 0xFF49454F, w = 300f).let { n ->
            nodes[nodes.indexOf(n)] = n.copy(textAlign = TextAlignment.CENTER)
        }
        rect(p, tr("Follow button", "Кнопка"), 492f + 126f, 372f, 160f, 40f, 0xFF6750A4, 20f)
        text(p, tr("Button label", "Надпись"), 492f + 126f, 382f, tr("Follow", "Подписаться"), 14f, 0xFFFFFFFF, 500, w = 160f).let { n ->
            nodes[nodes.indexOf(n)] = n.copy(textAlign = TextAlignment.CENTER)
        }
        listOf(0xFFEADDFF, 0xFFFFD8E4, 0xFFE8DEF8, 0xFFD0BCFF, 0xFFEFB8C8, 0xFFCCC2DC).forEachIndexed { i, c ->
            val col = i % 3
            val row = i / 3
            rect(p, tr("Shot", "Работа") + " ${i + 1}", 492f + 16f + col * 128f, 448f + row * 128f, 124f, 124f, c, 16f)
        }

        // ---------- Welcome note
        val note = Node(
            id(), NodeType.FRAME, tr("Start here", "Начните здесь"), null, 984f, 0f, 360f, 10f, cornerRadius = 28f,
            fills = listOf(Fill(0xFF4F378B)),
            layout = AutoLayout(LayoutDirection.VERTICAL, gap = 14f, paddingH = 28f, paddingV = 28f, hug = true),
        )
        nodes += note
        text(note.id, tr("Welcome", "Привет"), 0f, 0f, tr("Welcome to Noderaft", "Добро пожаловать в Noderaft"), 26f, 0xFFFFFFFF, 500)
        val tips = if (app.maket.ui.I18n.ru) listOf(
            "Нажмите на объект, чтобы выбрать его",
            "Перетащите, чтобы переместить",
            "Цвет — кружок в нижней панели",
            "Два пальца — двигать и масштабировать",
            "Касание двумя пальцами — отменить",
            "Долгое нажатие — меню действий",
        ) else listOf(
            "Tap any object to select it",
            "Drag to move it around",
            "Tap the color dot below to recolor",
            "Use two fingers to pan and zoom",
            "Two-finger tap to undo",
            "Long press for more actions",
        )
        tips.forEachIndexed { i, t ->
            text(note.id, tr("Tip", "Совет") + " ${i + 1}", 0f, 0f, "${i + 1}.  $t", 16f, 0xFFEADDFF, w = 304f)
        }

        // A small prototype to try with Play: "Open" goes to the profile, a tap on its cover comes back
        val links = mapOf(
            openButton.id to Reaction(ProtoTrigger.TAP, ProtoAction.NAVIGATE, target = profile.id, anim = ProtoAnim.SMART, easing = ProtoEasing.GENTLE),
            cover.id to Reaction(ProtoTrigger.TAP, ProtoAction.BACK),
        )
        val linked = nodes.map { n -> links[n.id]?.let { n.withInteractions(listOf(it)) } ?: n }

        return Document(
            id = newId(),
            name = tr("Getting started", "Начало работы"),
            pages = listOf(
                Page(newId(), tr("Screens", "Экраны"), linked.normalized(), flows = listOf(Flow(newId(), tr("Main flow", "Основной поток"), home.id))),
                Page(newId(), tr("Components", "Компоненты")),
            ),
            createdAt = now,
            updatedAt = now,
        )
    }
}
