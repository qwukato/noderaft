// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.model.AutoLayout
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.Shadow
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.normalized

object Samples {
    fun doc(): Document {
        val nodes = mutableListOf<Node>()
        fun add(n: Node) = nodes.add(n)
        add(Node("f1", NodeType.FRAME, "Главная", x = 0f, y = 0f, w = 412f, h = 917f, fills = listOf(Fill(0xFFFEF7FF))))
        add(Node("bar", NodeType.RECT, "App bar", "f1", 0f, 0f, 412f, 112f, fills = listOf(Fill(0xFFF3EDF7))))
        add(Node("title", NodeType.TEXT, "Заголовок", "f1", 24f, 56f, 300f, 36f, text = "Привет, Makeit", fontSize = 28f, fills = listOf(Fill(0xFF1D1B20))))
        add(Node("avatar", NodeType.ELLIPSE, "Аватар", "f1", 340f, 56f, 40f, 40f, fills = listOf(Fill(0xFFEADDFF))))
        add(Node("card", NodeType.RECT, "Карточка", "f1", 16f, 136f, 380f, 200f, cornerRadius = 24f, fills = listOf(Fill(0xFFEADDFF)), shadow = Shadow()))
        add(Node("cardText", NodeType.TEXT, "Текст карточки", "f1", 40f, 160f, 300f, 24f, text = "Новый проект", fontSize = 22f, fontWeight = 500, fills = listOf(Fill(0xFF4F378B))))
        add(Node("star", NodeType.STAR, "Звезда", "f1", 300f, 236f, 72f, 72f, fills = listOf(Fill(0xFF6750A4))))
        add(Node("btn", NodeType.RECT, "Кнопка", "f1", 24f, 360f, 160f, 40f, cornerRadius = 20f, fills = listOf(Fill(0xFF6750A4))))
        add(Node("btnText", NodeType.TEXT, "Текст кнопки", "f1", 70f, 370f, 80f, 20f, text = "Создать", fontSize = 14f, fontWeight = 500, fills = listOf(Fill(0xFFFFFFFF)), textAlign = TextAlignment.CENTER))
        add(
            Node(
                "list", NodeType.FRAME, "Список", "f1", 16f, 430f, 380f, 10f, fills = listOf(Fill(0xFFF7F2FA)), cornerRadius = 16f,
                layout = AutoLayout(LayoutDirection.VERTICAL, gap = 8f, paddingH = 16f, paddingV = 16f, align = LayoutAlign.START, hug = true),
            )
        )
        repeat(3) { i ->
            add(Node("row$i", NodeType.RECT, "Строка ${i + 1}", "list", 0f, 0f, 348f, 56f, cornerRadius = 12f, fills = listOf(Fill(0xFFE8DEF8))))
        }
        add(Node("line", NodeType.LINE, "Стрелка", "f1", 40f, 760f, 200f, 0f, points = listOf(app.maket.model.Pt(0f, 0f), app.maket.model.Pt(200f, 0f)), strokes = listOf(StrokeStyle(0xFF7D5260, 3f)), arrowEnd = true))
        add(Node("f2", NodeType.FRAME, "Профиль", x = 492f, y = 0f, w = 412f, h = 917f, fills = listOf(Fill(0xFFFFFFFF))))
        add(Node("p1", NodeType.ELLIPSE, "Фото", "f2", 638f, 80f, 120f, 120f, fills = listOf(Fill(0xFFD0BCFF))))
        add(Node("p2", NodeType.TEXT, "Имя", "f2", 592f, 220f, 212f, 32f, text = "Анна Смирнова", fontSize = 24f, textAlign = TextAlignment.CENTER, fills = listOf(Fill(0xFF1D1B20))))
        return Document(
            id = "sample",
            name = "Мобильное приложение",
            pages = listOf(Page("pg1", "Экраны", nodes.normalized()), Page("pg2", "Компоненты")),
            createdAt = 1L,
            updatedAt = 1L,
        )
    }
}
