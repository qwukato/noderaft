// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import app.maket.ui.tr

/** Groups of the iOS symbols, like the sidebar of Apple's SF Symbols app. */
enum class IosSymbolCategory(val key: String) {
    POPULAR(""), COMMUNICATION("COMMUNICATION"), WEATHER("WEATHER"), MAPS("MAPS"), OBJECTS("OBJECTS"), DEVICES("DEVICES"),
    CONNECTIVITY("CONNECTIVITY"), TRANSPORT("TRANSPORT"), PEOPLE("PEOPLE"), NATURE("NATURE"), EDITING("EDITING"),
    TEXT("TEXT"), MEDIA("MEDIA"), KEYBOARD("KEYBOARD"), COMMERCE("COMMERCE"), TIME("TIME"), HEALTH("HEALTH"),
    SHAPES("SHAPES"), ARROWS("ARROWS"), MATH("MATH"), SYMBOLS("SYMBOLS");

    val title: String
        get() = when (this) {
            POPULAR -> tr("Popular", "Популярные")
            COMMUNICATION -> tr("Communication", "Общение")
            WEATHER -> tr("Weather", "Погода")
            MAPS -> tr("Maps & places", "Карты и места")
            OBJECTS -> tr("Objects & tools", "Предметы")
            DEVICES -> tr("Devices", "Устройства")
            CONNECTIVITY -> tr("Connectivity", "Связь")
            TRANSPORT -> tr("Transport", "Транспорт")
            PEOPLE -> tr("People", "Люди")
            NATURE -> tr("Nature", "Природа")
            EDITING -> tr("Editing", "Правка")
            TEXT -> tr("Text formatting", "Текст")
            MEDIA -> tr("Media", "Медиа")
            KEYBOARD -> tr("Keyboard", "Клавиатура")
            COMMERCE -> tr("Commerce", "Покупки")
            TIME -> tr("Time", "Время")
            HEALTH -> tr("Health", "Здоровье")
            SHAPES -> tr("Shapes", "Фигуры")
            ARROWS -> tr("Arrows", "Стрелки")
            MATH -> tr("Math", "Математика")
            SYMBOLS -> tr("Signs", "Знаки")
        }
}

/**
 * iOS-style symbols (Framework7 Icons, MIT — drawn after SF Symbols, same names with `_` for `.`):
 * outline and filled variants, grouped by category, with plain-word search in English and Russian.
 */
object IosSymbols {
    private val data: Map<String, String> by lazy {
        val m = HashMap<String, String>(1200)
        for (chunk in iosSymbolChunks()) {
            var i = 0
            while (i + 1 < chunk.size) { m[chunk[i]] = chunk[i + 1]; i += 2 }
        }
        m
    }

    /** Base names (without `_fill`) by category. */
    val byCategory: Map<IosSymbolCategory, List<String>> by lazy {
        val c = IosSymbolCategories
        fun split(s: String) = s.split(' ').filter { it.isNotEmpty() }
        IosSymbolCategory.entries.associateWith { cat ->
            when (cat) {
                IosSymbolCategory.POPULAR -> popular.filter { has(it) }
                IosSymbolCategory.COMMUNICATION -> split(c.COMMUNICATION)
                IosSymbolCategory.WEATHER -> split(c.WEATHER)
                IosSymbolCategory.MAPS -> split(c.MAPS)
                IosSymbolCategory.OBJECTS -> split(c.OBJECTS)
                IosSymbolCategory.DEVICES -> split(c.DEVICES)
                IosSymbolCategory.CONNECTIVITY -> split(c.CONNECTIVITY)
                IosSymbolCategory.TRANSPORT -> split(c.TRANSPORT)
                IosSymbolCategory.PEOPLE -> split(c.PEOPLE)
                IosSymbolCategory.NATURE -> split(c.NATURE)
                IosSymbolCategory.EDITING -> split(c.EDITING)
                IosSymbolCategory.TEXT -> split(c.TEXT)
                IosSymbolCategory.MEDIA -> split(c.MEDIA)
                IosSymbolCategory.KEYBOARD -> split(c.KEYBOARD)
                IosSymbolCategory.COMMERCE -> split(c.COMMERCE)
                IosSymbolCategory.TIME -> split(c.TIME)
                IosSymbolCategory.HEALTH -> split(c.HEALTH)
                IosSymbolCategory.SHAPES -> split(c.SHAPES)
                IosSymbolCategory.ARROWS -> split(c.ARROWS)
                IosSymbolCategory.MATH -> split(c.MATH)
                IosSymbolCategory.SYMBOLS -> split(c.SYMBOLS)
            }
        }
    }

    /** Every base name, popular ones first. */
    val all: List<String> by lazy {
        val seen = LinkedHashSet<String>()
        byCategory.values.forEach { seen.addAll(it) }
        seen.toList()
    }

    private val popular = listOf(
        "house", "search", "gear", "person", "person_crop_circle", "heart", "star", "bell", "bookmark", "plus", "minus", "xmark",
        "checkmark", "ellipsis", "trash", "square_arrow_up", "pencil", "square_pencil", "paperplane", "envelope", "phone", "bubble_left",
        "camera", "photo", "videocam", "music_note", "play", "pause", "mic", "location", "map", "calendar", "clock", "alarm", "folder",
        "doc", "doc_text", "link", "lock", "eye", "globe", "cart", "bag", "creditcard", "gift", "wifi", "battery_100", "moon", "sun_max",
        "cloud", "bolt", "flame", "leaf", "info_circle", "question_circle", "exclamationmark_triangle", "chevron_left", "chevron_right",
        "chevron_down", "chevron_up", "arrow_left", "arrow_right", "arrow_clockwise", "square_grid_2x2", "list_bullet", "slider_horizontal_3",
        "line_horizontal_3_decrease", "tray", "archivebox", "flag", "tag", "airplane", "car", "hand_thumbsup", "hand_raised", "speaker_2",
        "speaker_slash", "headphones", "tv", "desktopcomputer", "keyboard", "printer", "gamecontroller", "book", "graduationcap", "cube",
        "lightbulb", "power", "qrcode", "barcode", "chart_bar", "chart_pie", "person_2", "person_3", "rectangle_stack", "square_on_square",
    )

    fun has(name: String) = data.containsKey(name) || data.containsKey(name + "_fill")

    /** The variant to draw: filled when asked and there is one (or when only the filled one exists). */
    fun variant(base: String, fill: Boolean): String? = when {
        fill && data.containsKey(base + "_fill") -> base + "_fill"
        data.containsKey(base) -> base
        data.containsKey(base + "_fill") -> base + "_fill"
        else -> null
    }

    private val cache = HashMap<String, Path>()

    /** A symbol as one path in a 24 × 24 box (like Material icons), or null. */
    fun path24(name: String): Path? {
        cache[name]?.let { return it }
        val d = data[name] ?: return null
        val p = PathParser().parsePathString(d).toPath()
        p.transform(Matrix().apply { scale(24f / 56f, 24f / 56f) })
        cache[name] = p
        return p
    }

    /** Plain words for symbols (and Russian ones), so "home" or "дом" finds `house`. */
    private val words: Map<String, List<String>> = mapOf(
        "home" to listOf("house"), "дом" to listOf("house"), "главн" to listOf("house"),
        "settings" to listOf("gear", "slider_horizontal_3"), "настрой" to listOf("gear", "slider_horizontal_3"), "шестер" to listOf("gear"),
        "поиск" to listOf("search"), "find" to listOf("search"), "лупа" to listOf("search"), "magnifyingglass" to listOf("search"),
        "user" to listOf("person"), "profile" to listOf("person", "person_crop_circle"), "профил" to listOf("person", "person_crop_circle"), "человек" to listOf("person"), "люди" to listOf("person_2", "person_3"),
        "close" to listOf("xmark"), "закры" to listOf("xmark"), "крест" to listOf("xmark"), "add" to listOf("plus"), "добав" to listOf("plus"), "плюс" to listOf("plus"),
        "delete" to listOf("trash", "delete_left"), "удал" to listOf("trash"), "корзин" to listOf("trash", "cart"), "edit" to listOf("pencil", "square_pencil"), "изменить" to listOf("pencil", "square_pencil"), "карандаш" to listOf("pencil"),
        "share" to listOf("square_arrow_up"), "поделит" to listOf("square_arrow_up"), "back" to listOf("chevron_left", "arrow_left"), "назад" to listOf("chevron_left", "arrow_left"),
        "menu" to listOf("line_horizontal_3", "ellipsis"), "меню" to listOf("line_horizontal_3", "ellipsis"), "more" to listOf("ellipsis"), "ещё" to listOf("ellipsis"),
        "like" to listOf("heart", "hand_thumbsup"), "сердц" to listOf("heart"), "лайк" to listOf("heart", "hand_thumbsup"), "избран" to listOf("star", "heart", "bookmark"), "звезд" to listOf("star"),
        "mail" to listOf("envelope"), "почт" to listOf("envelope"), "письм" to listOf("envelope"), "chat" to listOf("bubble_left", "bubble_left_bubble_right"), "сообщ" to listOf("bubble_left", "envelope"), "чат" to listOf("bubble_left"),
        "call" to listOf("phone"), "звон" to listOf("phone"), "телефон" to listOf("phone", "device_phone_portrait"), "time" to listOf("clock"), "время" to listOf("clock"), "час" to listOf("clock"), "будильник" to listOf("alarm"),
        "календар" to listOf("calendar"), "фото" to listOf("photo", "camera"), "камер" to listOf("camera"), "видео" to listOf("videocam", "film"), "video" to listOf("videocam", "film"), "музык" to listOf("music_note"),
        "микрофон" to listOf("mic"), "звук" to listOf("speaker_2"), "sound" to listOf("speaker_2"), "volume" to listOf("speaker_2"), "громк" to listOf("speaker_2"),
        "место" to listOf("location", "map"), "карт" to listOf("map", "creditcard"), "location" to listOf("location"), "замок" to listOf("lock"), "пароль" to listOf("lock", "key"),
        "глаз" to listOf("eye"), "уведом" to listOf("bell"), "колокол" to listOf("bell"), "notification" to listOf("bell"), "закладк" to listOf("bookmark"), "папк" to listOf("folder"), "документ" to listOf("doc"), "файл" to listOf("doc", "folder"),
        "ссылк" to listOf("link"), "интернет" to listOf("globe", "wifi"), "покуп" to listOf("cart", "bag"), "магазин" to listOf("bag", "cart"), "оплат" to listOf("creditcard"), "подар" to listOf("gift"),
        "погод" to listOf("cloud", "sun_max"), "солнц" to listOf("sun_max"), "луна" to listOf("moon"), "ночь" to listOf("moon"), "облак" to listOf("cloud"), "огонь" to listOf("flame"), "молни" to listOf("bolt"), "лист" to listOf("leaf"),
        "стрелк" to listOf("arrow_right", "chevron_right"), "галочк" to listOf("checkmark"), "check" to listOf("checkmark"), "done" to listOf("checkmark"), "готово" to listOf("checkmark"),
        "инфо" to listOf("info_circle"), "вопрос" to listOf("question_circle"), "внимани" to listOf("exclamationmark_triangle"), "warning" to listOf("exclamationmark_triangle"),
        "play" to listOf("play"), "пауз" to listOf("pause"), "воспроизв" to listOf("play"), "самолёт" to listOf("airplane"), "машин" to listOf("car"), "батаре" to listOf("battery_100"), "wifi" to listOf("wifi"), "вайфай" to listOf("wifi"),
    )

    /** Base names matching [query]: by symbol name, and by everyday words in English and Russian. */
    fun search(query: String): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        val key = q.replace(' ', '_').replace('.', '_')
        val direct = all.filter { key in it }
        val viaWords = words.filterKeys { it.startsWith(q) || q.startsWith(it) }.values.flatten().filter { has(it) }
        return (viaWords + direct).distinct()
    }
}
