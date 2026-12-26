// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.maket.ui.tr

/** Groups of the basic icons; [code] is how the data names them. */
enum class BasicIconCategory(val code: Char?) {
    POPULAR(null), SYSTEM('a'), ARROWS('e'), COMMUNICATION('c'), PEOPLE('b'), MEDIA('d'), EDITOR('i'), OFFICE('h'), DESIGN('j'), COMMERCE('g'),
    MAPS('f'), DEVICES('k'), OBJECTS('l'), NATURE('m'), WEATHER('n'), HEALTH('o'), GAMES('p');

    val title: String
        get() = when (this) {
            POPULAR -> tr("Popular", "Популярные")
            SYSTEM -> tr("Interface", "Интерфейс")
            ARROWS -> tr("Arrows", "Стрелки")
            COMMUNICATION -> tr("Communication", "Общение")
            PEOPLE -> tr("People", "Люди")
            MEDIA -> tr("Media", "Медиа")
            EDITOR -> tr("Text and editing", "Текст и правка")
            OFFICE -> tr("Work and files", "Работа и файлы")
            DESIGN -> tr("Design", "Дизайн")
            COMMERCE -> tr("Shopping and money", "Покупки и деньги")
            MAPS -> tr("Maps and travel", "Карты и поездки")
            DEVICES -> tr("Devices", "Устройства")
            OBJECTS -> tr("Objects", "Предметы")
            NATURE -> tr("Nature", "Природа")
            WEATHER -> tr("Weather", "Погода")
            HEALTH -> tr("Health and sport", "Здоровье и спорт")
            GAMES -> tr("Games", "Игры")
        }
}

/**
 * A plain icon pack that belongs to no one system: Phosphor Icons (MIT), an even 1.5 px line at 24 px and a filled twin
 * of each. The One UI kit uses it, and any component can. In component settings its icons are stored as "ph:name".
 */
object BasicIcons {
    const val PREFIX = "ph:"

    private class Entry(val cats: String, val tags: String, val line: String, val fill: String)

    private val data: Map<String, Entry> by lazy {
        val m = LinkedHashMap<String, Entry>(2000)
        for (c in basicIconChunks()) {
            var i = 0
            while (i + 3 < c.size) { val meta = c[i + 1]; m[c[i]] = Entry(meta.substringBefore('|'), meta.substringAfter('|'), c[i + 2], c[i + 3]); i += 4 }
        }
        m
    }

    val all: List<String> by lazy { data.keys.toList() }
    val count: Int get() = data.size
    fun has(name: String) = data.containsKey(name)

    private val popular = listOf(
        "house", "magnifying-glass", "gear-six", "user", "user-circle", "users", "heart", "star", "bell", "bookmark-simple", "plus", "minus", "x", "check", "check-circle",
        "dots-three", "dots-three-vertical", "list", "trash", "pencil-simple", "share-network", "export", "download-simple", "upload-simple", "copy", "link", "paperclip",
        "paper-plane-tilt", "envelope-simple", "chat-circle", "chats-circle", "phone", "video-camera", "camera", "image", "images", "microphone", "music-note", "play", "pause",
        "skip-back", "skip-forward", "speaker-high", "headphones", "map-pin", "map-trifold", "compass", "calendar-blank", "clock", "alarm", "timer", "folder", "file-text",
        "clipboard", "lock-simple", "key", "eye", "eye-slash", "fingerprint", "shield-check", "globe", "translate", "shopping-cart-simple", "bag", "credit-card", "wallet", "tag", "gift",
        "wifi-high", "bluetooth", "battery-full", "cell-signal-full", "airplane-tilt", "flashlight", "moon", "sun", "cloud", "cloud-rain", "lightning", "fire", "leaf", "drop",
        "info", "question", "warning", "warning-circle", "caret-left", "caret-right", "caret-down", "caret-up", "arrow-left", "arrow-right", "arrow-up", "arrow-down",
        "arrow-clockwise", "arrow-u-up-left", "squares-four", "dots-nine", "funnel-simple", "sliders-horizontal", "sort-ascending", "power", "sign-out", "qr-code", "scan",
        "chart-bar", "chart-line", "device-mobile", "desktop", "watch", "television-simple", "game-controller", "car", "bus", "bicycle", "coffee", "fork-knife", "barbell", "paw-print", "smiley",
    )

    fun byCategory(c: BasicIconCategory): List<String> = if (c.code == null) popular.filter { has(it) } else lists.getOrPut(c) { data.entries.filter { c.code in it.value.cats }.map { it.key } }
    private val lists = HashMap<BasicIconCategory, List<String>>()

    private val vectors = HashMap<String, ImageVector>()

    /** The icon as a vector (24 dp), outlined or filled. */
    fun vector(name: String, fill: Boolean = false): ImageVector? {
        val e = data[name] ?: return null
        return vectors.getOrPut(if (fill) "$name#" else name) {
            ImageVector.Builder(name, 24.dp, 24.dp, 256f, 256f).addPath(addPathNodes(if (fill) e.fill else e.line), fill = SolidColor(Color.Black)).build()
        }
    }

    private val paths = HashMap<String, Path>()
    fun path24(name: String, fill: Boolean): Path? = paths[if (fill) "$name#" else name] ?: vector(name, fill)?.toPath24()?.also { paths[if (fill) "$name#" else name] = it }

    /** The pack's icon for a Material icon's name, so older files and settings follow the kit's look. */
    fun forMaterial(name: String): String? = fromMaterial[name]

    /** Icons matching [query]: names first, then their tags; Russian words are understood through [ru]. */
    fun search(query: String): List<String> {
        val q = query.trim().lowercase().replace('ё', 'е')
        if (q.isEmpty()) return all
        val asked = LinkedHashSet<String>()
        if (q.any { it in 'а'..'я' }) ru.forEach { (k, v) -> if (q.startsWith(k) || k.startsWith(q)) asked += v.split(' ') } else asked += q.replace(' ', '-')
        if (asked.isEmpty()) return emptyList()
        fun rank(name: String, e: Entry): Int = asked.minOf { a ->
            val words = name.split('-')
            when { name == a -> 0; words.first() == a -> 1; a in words -> 2; name.startsWith(a) -> 3; a in name -> 4; e.tags.split(',').any { it == a || it.startsWith(a) } -> 5; else -> 99 }
        }
        return data.entries.map { it.key to rank(it.key, it.value) }.filter { it.second < 99 }.sortedBy { it.second }.map { it.first }
    }

    /** Beginnings of Russian words → what to look for. */
    private val ru: List<Pair<String, String>> = listOf(
        "дом" to "house", "главн" to "house", "поиск" to "magnifying-glass", "найти" to "magnifying-glass", "лупа" to "magnifying-glass", "настрой" to "gear sliders", "шестер" to "gear",
        "профил" to "user", "человек" to "user person", "люди" to "users", "пользоват" to "user", "сердц" to "heart", "лайк" to "heart thumbs", "звезд" to "star", "избран" to "star heart bookmark",
        "уведомл" to "bell", "колокол" to "bell", "закладк" to "bookmark", "плюс" to "plus", "добав" to "plus", "минус" to "minus", "закры" to "x", "крест" to "x cross", "галоч" to "check", "готов" to "check",
        "меню" to "list dots", "еще" to "dots", "точк" to "dots", "удал" to "trash", "корзин" to "trash shopping-cart basket", "каранд" to "pencil", "измен" to "pencil", "редакт" to "pencil", "правк" to "pencil",
        "подел" to "share export", "отправ" to "paper-plane", "скач" to "download", "загруз" to "download upload", "копир" to "copy", "ссылк" to "link", "скреп" to "paperclip", "вставк" to "clipboard",
        "почт" to "envelope mailbox", "письм" to "envelope", "чат" to "chat", "сообщ" to "chat envelope", "звон" to "phone", "телефон" to "phone device-mobile", "видео" to "video film", "камер" to "camera", "фото" to "camera image",
        "картин" to "image", "галере" to "images", "микроф" to "microphone", "музык" to "music", "нот" to "music-note note", "пауз" to "pause", "воспр" to "play", "звук" to "speaker", "громк" to "speaker", "наушн" to "headphones",
        "мест" to "map-pin", "карт" to "map credit-card cards", "метк" to "map-pin tag", "компас" to "compass", "календ" to "calendar", "дат" to "calendar", "час" to "clock watch", "врем" to "clock timer hourglass", "будильн" to "alarm", "таймер" to "timer",
        "папк" to "folder", "файл" to "file", "докум" to "file", "замок" to "lock", "замк" to "lock", "ключ" to "key wrench", "парол" to "password key lock", "глаз" to "eye", "отпечат" to "fingerprint", "щит" to "shield", "защит" to "shield",
        "интерн" to "globe wifi", "глобус" to "globe", "язык" to "translate globe", "перевод" to "translate", "магаз" to "storefront bag", "покуп" to "shopping-cart bag", "сумк" to "bag handbag", "кошел" to "wallet", "деньг" to "money currency coins", "монет" to "coin", "цен" to "tag", "подар" to "gift",
        "вайфай" to "wifi", "блютуз" to "bluetooth", "батар" to "battery", "заряд" to "battery charging", "сигнал" to "cell-signal", "самолет" to "airplane", "фонар" to "flashlight lamp", "луна" to "moon", "ноч" to "moon", "солнц" to "sun", "день" to "sun",
        "облак" to "cloud", "дожд" to "rain umbrella", "снег" to "snow", "молни" to "lightning", "погод" to "cloud sun thermometer", "ветер" to "wind", "огон" to "fire flame", "лист" to "leaf", "дерев" to "tree", "цвет" to "flower palette", "капл" to "drop", "вод" to "drop waves",
        "инфо" to "info", "вопрос" to "question", "помощ" to "question lifebuoy", "вниман" to "warning", "ошибк" to "warning x-circle", "стрел" to "arrow caret", "назад" to "arrow-left caret-left", "вперед" to "arrow-right caret-right", "вверх" to "arrow-up caret-up", "вниз" to "arrow-down caret-down",
        "обнов" to "arrow-clockwise arrows-clockwise", "отмен" to "arrow-u-up-left x", "сетк" to "squares-four grid", "фильтр" to "funnel", "сортир" to "sort", "питан" to "power", "выход" to "sign-out", "вход" to "sign-in", "график" to "chart", "диаграм" to "chart",
        "компьют" to "desktop laptop", "ноутбук" to "laptop", "телевиз" to "television", "планш" to "device-tablet", "клавиат" to "keyboard", "мыш" to "mouse", "принтер" to "printer", "игр" to "game puzzle", "геймпад" to "game-controller",
        "машин" to "car", "автобус" to "bus", "поезд" to "train", "велос" to "bicycle", "корабл" to "boat", "ракет" to "rocket", "кофе" to "coffee", "еда" to "fork-knife pizza hamburger", "ресторан" to "fork-knife", "спорт" to "barbell ball", "мяч" to "ball", "бег" to "run", "лап" to "paw", "кот" to "cat", "собак" to "dog",
        "смайл" to "smiley", "книг" to "book", "учеб" to "graduation book", "работ" to "briefcase", "портф" to "briefcase", "лампоч" to "lightbulb", "иде" to "lightbulb", "кист" to "paint-brush", "палитр" to "palette", "слои" to "stack", "код" to "code", "робот" to "robot", "врач" to "first-aid stethoscope", "лекарст" to "pill", "пульс" to "heartbeat",
        "флаг" to "flag", "корон" to "crown", "кубок" to "trophy", "медал" to "medal", "празд" to "confetti balloon", "торт" to "cake", "кров" to "bed drop", "зонт" to "umbrella", "ножниц" to "scissors", "молот" to "hammer", "инструм" to "wrench toolbox",
    )

    private val fromMaterial: Map<String, String> = mapOf(
        "Home" to "house", "Search" to "magnifying-glass", "Settings" to "gear-six", "Menu" to "list", "Close" to "x", "Clear" to "x", "Cancel" to "x-circle",
        "Check" to "check", "Done" to "check", "DoneAll" to "checks", "CheckCircle" to "check-circle", "Add" to "plus", "AddCircle" to "plus-circle",
        "Remove" to "minus", "Delete" to "trash", "DeleteOutline" to "trash", "Edit" to "pencil-simple", "Create" to "pencil-simple", "Refresh" to "arrow-clockwise",
        "Sync" to "arrows-clockwise", "Autorenew" to "arrows-clockwise", "Save" to "floppy-disk", "Print" to "printer", "ContentCopy" to "copy",
        "ContentCut" to "scissors", "ContentPaste" to "clipboard", "Share" to "share-network", "Link" to "link", "AttachFile" to "paperclip",
        "Attachment" to "paperclip", "Bookmark" to "bookmark-simple", "BookmarkBorder" to "bookmark-simple", "Bookmarks" to "bookmarks-simple", "Favorite" to "heart",
        "FavoriteBorder" to "heart", "Star" to "star", "StarBorder" to "star", "StarOutline" to "star", "StarHalf" to "star-half", "ThumbUp" to "thumbs-up",
        "ThumbDown" to "thumbs-down", "Visibility" to "eye", "VisibilityOff" to "eye-slash", "Lock" to "lock-simple", "LockOpen" to "lock-simple-open",
        "VpnKey" to "key", "Key" to "key", "Person" to "user", "PersonOutline" to "user", "People" to "users", "Group" to "users-three", "PersonAdd" to "user-plus",
        "AccountCircle" to "user-circle", "Notifications" to "bell", "NotificationsNone" to "bell", "NotificationsOff" to "bell-slash",
        "MoreVert" to "dots-three-vertical", "MoreHoriz" to "dots-three", "ExpandMore" to "caret-down", "ExpandLess" to "caret-up", "KeyboardArrowDown" to "caret-down",
        "KeyboardArrowUp" to "caret-up", "KeyboardArrowRight" to "caret-right", "KeyboardArrowLeft" to "caret-left", "ChevronRight" to "caret-right",
        "ChevronLeft" to "caret-left", "ArrowBack" to "arrow-left", "ArrowForward" to "arrow-right", "ArrowUpward" to "arrow-up", "ArrowDownward" to "arrow-down",
        "ArrowDropDown" to "caret-down", "SwapVert" to "arrows-down-up", "SwapHoriz" to "arrows-left-right", "Photo" to "image", "Image" to "image",
        "PhotoCamera" to "camera", "CameraAlt" to "camera", "PhotoLibrary" to "images", "Collections" to "images", "Videocam" to "video-camera", "Movie" to "film-strip",
        "MusicNote" to "music-note", "Headphones" to "headphones", "Mic" to "microphone", "MicOff" to "microphone-slash", "VolumeUp" to "speaker-high",
        "VolumeOff" to "speaker-x", "VolumeDown" to "speaker-low", "Speaker" to "speaker-high", "PlayArrow" to "play", "Pause" to "pause", "Stop" to "stop",
        "SkipNext" to "skip-forward", "SkipPrevious" to "skip-back", "FastForward" to "fast-forward", "FastRewind" to "rewind", "Shuffle" to "shuffle",
        "Repeat" to "repeat", "Email" to "envelope-simple", "Mail" to "envelope-simple", "Sms" to "chat-circle-dots", "Chat" to "chat-circle",
        "ChatBubble" to "chat-circle", "Message" to "chat-circle-text", "Forum" to "chats-circle", "Call" to "phone", "Phone" to "phone", "Send" to "paper-plane-tilt",
        "NearMe" to "paper-plane-tilt", "Reply" to "arrow-bend-up-left", "Contacts" to "address-book", "Wifi" to "wifi-high", "WifiOff" to "wifi-slash",
        "Bluetooth" to "bluetooth", "BatteryFull" to "battery-full", "BatteryChargingFull" to "battery-charging", "SignalCellularAlt" to "cell-signal-full",
        "Flight" to "airplane-tilt", "FlightTakeoff" to "airplane-takeoff", "FlashOn" to "flashlight", "FlashOff" to "lightning-slash", "Bolt" to "lightning",
        "MyLocation" to "gps-fix", "LocationOn" to "map-pin", "Place" to "map-pin", "Map" to "map-trifold", "Navigation" to "navigation-arrow",
        "Directions" to "signpost", "Cast" to "screencast", "Alarm" to "alarm", "Timer" to "timer", "Schedule" to "clock", "AccessTime" to "clock",
        "History" to "clock-counter-clockwise", "Event" to "calendar-blank", "CalendarToday" to "calendar-blank", "CalendarMonth" to "calendar-dots",
        "DateRange" to "calendar", "WbSunny" to "sun", "LightMode" to "sun", "DarkMode" to "moon", "NightsStay" to "moon-stars", "Cloud" to "cloud",
        "Folder" to "folder", "FolderOpen" to "folder-open", "Description" to "file-text", "InsertDriveFile" to "file", "Article" to "article",
        "Download" to "download-simple", "Upload" to "upload-simple", "CloudDownload" to "cloud-arrow-down", "CloudUpload" to "cloud-arrow-up",
        "ShoppingCart" to "shopping-cart-simple", "ShoppingBag" to "bag", "LocalMall" to "bag", "Store" to "storefront", "CreditCard" to "credit-card",
        "Payment" to "credit-card", "AccountBalanceWallet" to "wallet", "AttachMoney" to "currency-dollar", "LocalOffer" to "tag", "CardGiftcard" to "gift",
        "Info" to "info", "Help" to "question", "HelpOutline" to "question", "Warning" to "warning", "Error" to "warning-circle", "ErrorOutline" to "warning-circle",
        "ReportProblem" to "warning", "Language" to "globe", "Public" to "globe-hemisphere-west", "Translate" to "translate", "Apps" to "dots-nine",
        "GridView" to "squares-four", "Dashboard" to "squares-four", "ViewList" to "list-bullets", "List" to "list-bullets", "FilterList" to "funnel-simple",
        "Sort" to "sort-ascending", "Tune" to "sliders-horizontal", "Palette" to "palette", "Brush" to "paint-brush", "Computer" to "desktop", "Laptop" to "laptop",
        "Smartphone" to "device-mobile", "PhoneAndroid" to "device-mobile", "PhoneIphone" to "device-mobile", "Tablet" to "device-tablet", "Tv" to "television-simple",
        "Watch" to "watch", "Keyboard" to "keyboard", "Mouse" to "mouse", "Memory" to "cpu", "Work" to "briefcase", "School" to "graduation-cap", "Book" to "book-open",
        "MenuBook" to "book-open", "Restaurant" to "fork-knife", "LocalCafe" to "coffee", "DirectionsCar" to "car", "DirectionsBus" to "bus",
        "DirectionsBike" to "bicycle", "DirectionsWalk" to "person-simple-walk", "DirectionsRun" to "person-simple-run", "Train" to "train",
        "FitnessCenter" to "barbell", "Pets" to "paw-print", "Flag" to "flag", "Explore" to "compass", "Lightbulb" to "lightbulb", "Power" to "power",
        "PowerSettingsNew" to "power", "Logout" to "sign-out", "Login" to "sign-in", "QrCode" to "qr-code", "QrCodeScanner" to "scan", "Fingerprint" to "fingerprint",
        "Security" to "shield-check", "Shield" to "shield", "VerifiedUser" to "shield-check", "BarChart" to "chart-bar", "PieChart" to "chart-pie-slice",
        "ShowChart" to "chart-line", "TrendingUp" to "trend-up", "Analytics" to "chart-bar", "Bed" to "bed", "Hotel" to "bed", "Archive" to "archive", "Inbox" to "tray",
        "Drafts" to "envelope-open", "Code" to "code", "Terminal" to "terminal-window", "BugReport" to "bug", "Extension" to "puzzle-piece",
        "SportsEsports" to "game-controller", "Celebration" to "confetti", "Undo" to "arrow-u-up-left", "Redo" to "arrow-u-up-right",
        "ZoomIn" to "magnifying-glass-plus", "ZoomOut" to "magnifying-glass-minus", "Fullscreen" to "corners-out", "FullscreenExit" to "corners-in",
        "OpenInNew" to "arrow-square-out", "Launch" to "arrow-square-out", "RadioButtonUnchecked" to "circle", "RadioButtonChecked" to "radio-button",
        "CheckBox" to "check-square", "CheckBoxOutlineBlank" to "square", "ToggleOn" to "toggle-right", "ToggleOff" to "toggle-left", "Layers" to "stack",
        "Widgets" to "squares-four", "Gesture" to "scribble", "WaterDrop" to "drop", "Air" to "wind", "AcUnit" to "snowflake", "Thermostat" to "thermometer",
        "Umbrella" to "umbrella", "Park" to "tree", "LocalFireDepartment" to "fire", "LocalHospital" to "first-aid", "Block" to "prohibit",
        "DoNotDisturb" to "minus-circle", "PushPin" to "push-pin", "Subtitles" to "subtitles", "Camera" to "camera", "Face" to "smiley", "Mood" to "smiley",
        "EmojiEmotions" to "smiley", "Badge" to "identification-badge", "Business" to "buildings", "Apartment" to "buildings", "Usb" to "usb", "SimCard" to "sim-card",
        "Storage" to "hard-drives", "Dns" to "hard-drives", "AirplanemodeActive" to "airplane-tilt", "ScreenRotation" to "device-rotate",
        "ClosedCaption" to "closed-captioning", "Nfc" to "contactless-payment",
    )
}

/**
 * The look picked for an icon in a component's settings stands after its name: "Home@2". 0 outlined, 1 filled, 2 rounded,
 * 3 sharp; no mark — whatever the component gives it (outlined, and filled where it is on).
 */
fun iconAndLook(name: String): Pair<String, Int?> {
    val i = name.lastIndexOf('@')
    return if (i <= 0) name to null else name.substring(0, i) to name.substring(i + 1).toIntOrNull()?.takeIf { it in 0..3 }
}

/** An icon chosen in a component's settings: "ph:name" from the basic pack, otherwise a bundled Material icon. */
fun iconByName(name: String?, filled: Boolean = false): ImageVector? {
    if (name == null) return null
    val (n, look) = iconAndLook(name)
    val fill = if (look != null) look != 0 else filled
    return when {
        n.startsWith(OneIcons.PREFIX) -> OneIcons.byName(n)?.vector
        n.startsWith(BasicIcons.PREFIX) -> BasicIcons.vector(n.removePrefix(BasicIcons.PREFIX), fill)
        else -> BundledIcons.firstOrNull { it.name == n }?.vector?.invoke(look ?: if (filled) 1 else 0)
    }
}

/** The same, but in the basic pack's look when it has that icon (the One UI kit). */
fun basicIconByName(name: String?, filled: Boolean = false): ImageVector? {
    if (name == null) return null
    val (n, look) = iconAndLook(name)
    // (rounded and sharp are Material's own: asked for by name, they stay Material's)
    val basic = if (look == 2 || look == 3) null else BasicIcons.forMaterial(n)
    return basic?.let { BasicIcons.vector(it, if (look != null) look == 1 else filled) } ?: iconByName(name, filled)
}
