// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import app.maket.model.AutoLayout
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FontKind
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.newId
import app.maket.model.scaled
import app.maket.ui.tr

/** Material 3 baseline (light) roles used by the component library. */
object M3 {
    const val primary = 0xFF6750A4
    const val onPrimary = 0xFFFFFFFF
    const val primaryContainer = 0xFFEADDFF
    const val onPrimaryContainer = 0xFF4F378B
    const val secondary = 0xFF625B71
    const val secondaryContainer = 0xFFE8DEF8
    const val onSecondaryContainer = 0xFF4A4458
    const val tertiaryContainer = 0xFFFFD8E4
    const val onTertiaryContainer = 0xFF633B48
    const val surface = 0xFFFEF7FF
    const val surfaceLow = 0xFFF7F2FA
    const val surfaceContainer = 0xFFF3EDF7
    const val surfaceHigh = 0xFFECE6F0
    const val surfaceHighest = 0xFFE6E0E9
    const val onSurface = 0xFF1D1B20
    const val onSurfaceVariant = 0xFF49454F
    const val outline = 0xFF79747E
    const val outlineVariant = 0xFFCAC4D0
    const val error = 0xFFB3261E
    const val inverseSurface = 0xFF322F35
    const val inverseOnSurface = 0xFFF5EFF7
    const val inversePrimary = 0xFFD0BCFF
}

enum class LibCategory {
    EXPRESSIVE, BUTTONS, FAB, CHIPS, SELECTION, INPUTS, NAVIGATION, CONTAINMENT, COMMUNICATION, PICKERS,
    IOS_CONTROLS, IOS_BARS, IOS_LISTS, IOS_PRESENT, IOS_MATERIALS, IOS_SYSTEM,
    ONE_CONTROLS, ONE_BARS, ONE_LISTS, ONE_POPUPS, ONE_SYSTEM;

    /** Part of the iOS 26 kit (the rest are Material 3). */
    val ios: Boolean get() = name.startsWith("IOS_")
    /** The kit it belongs to: 0 Material 3, 1 iOS 26, 2 One UI. */
    val kit: Int get() = if (ios) 1 else if (name.startsWith("ONE_")) 2 else 0

    val title: String
        get() = when (this) {
            EXPRESSIVE -> tr("M3 Expressive", "M3 Expressive")
            PICKERS -> tr("Pickers & menus", "Пикеры и меню")
            BUTTONS -> tr("Buttons", "Кнопки")
            FAB -> tr("FAB", "FAB")
            CHIPS -> tr("Chips", "Чипы")
            SELECTION -> tr("Selection", "Выбор")
            INPUTS -> tr("Text fields", "Поля ввода")
            NAVIGATION -> tr("Navigation", "Навигация")
            CONTAINMENT -> tr("Containers", "Контейнеры")
            COMMUNICATION -> tr("Feedback", "Обратная связь")
            IOS_CONTROLS -> tr("Controls", "Элементы управления")
            IOS_BARS -> tr("Bars", "Панели")
            IOS_LISTS -> tr("Lists & pickers", "Списки и выбор")
            IOS_PRESENT -> tr("Alerts & sheets", "Алерты и шторки")
            IOS_MATERIALS -> tr("Glass & materials", "Стекло и материалы")
            IOS_SYSTEM, ONE_SYSTEM -> tr("System", "Система")
            ONE_CONTROLS -> tr("Controls", "Элементы управления")
            ONE_BARS -> tr("Bars and tabs", "Панели и вкладки")
            ONE_LISTS -> tr("Lists and input", "Списки и ввод")
            ONE_POPUPS -> tr("Dialogs and menus", "Диалоги и меню")
        }
}

/** One component of the library: [build] places it with its top-left at the given point. */
class LibItem(
    val key: String,
    val category: LibCategory,
    val title: () -> String,
    val note: () -> String,
    val build: (Offset) -> List<Node>,
    /** Configurable component behind this item (Properties → Component shows its settings). */
    val param: ParamComponent? = null,
    val preset: Map<String, String> = emptyMap(),
) {
    /** Items that are variants of one component (switchable in Properties → Component). */
    val group: String? get() = VariantGroups.entries.firstOrNull { key in it.value }?.key
}

private val VariantGroups = mapOf(
    "button" to listOf("btn-filled", "btn-tonal", "btn-outlined", "btn-elevated", "btn-text", "btn-icon"),
    "fab" to listOf("fab-small", "fab", "fab-large", "fab-extended"),
    "chip" to listOf("chip-assist", "chip-input", "chip-suggestion"),
    "card" to listOf("card-elevated", "card-filled", "card-outlined"),
    "field" to listOf("tf-filled", "tf-outlined", "tf-error"),
    "progress" to listOf("progress-linear", "m3e-wavy-linear", "progress-circular", "m3e-wavy-circular"),
    "topbar" to listOf("topbar", "topbar-large", "m3e-search-app-bar"),
    "navbar" to listOf("navbar", "m3e-navbar", "m3e-docked-toolbar"),
    "rail" to listOf("rail", "m3e-rail-expanded", "drawer"),
    "toolbar" to listOf("m3e-floating-toolbar", "m3e-floating-toolbar-vibrant"),
    "slider" to listOf("slider", "m3e-wavy-slider", "m3e-slider-inset"),
)

fun LibItem.variants(): List<LibItem> {
    val keys = VariantGroups[group ?: return emptyList()] ?: return emptyList()
    return keys.mapNotNull { k -> AllLibrary.firstOrNull { it.key == k } }
}

private fun elevation(level: Int): List<Effect> = when (level) {
    0 -> emptyList()
    1 -> listOf(Effect(EffectType.DROP_SHADOW, color = 0x26000000, y = 1f, blur = 3f, spread = 1f), Effect(EffectType.DROP_SHADOW, color = 0x4D000000, y = 1f, blur = 2f))
    2 -> listOf(Effect(EffectType.DROP_SHADOW, color = 0x26000000, y = 2f, blur = 6f, spread = 2f), Effect(EffectType.DROP_SHADOW, color = 0x4D000000, y = 1f, blur = 2f))
    else -> listOf(Effect(EffectType.DROP_SHADOW, color = 0x26000000, y = 4f, blur = 8f, spread = 3f), Effect(EffectType.DROP_SHADOW, color = 0x4D000000, y = 1f, blur = 3f))
}

/** Tiny builder DSL: coordinates are relative to the component's origin. */
internal class B(val o: Offset) {
    val nodes = mutableListOf<Node>()

    /** Coordinates are local to the parent: a child at (16, 16) sits 16 px inside its parent's corner. */
    private fun add(n: Node): String {
        val p = n.parentId?.let { id -> nodes.lastOrNull { it.id == id } }
        nodes += if (p == null) n else n.copy(x = n.x + (p.x - o.x), y = n.y + (p.y - o.y))
        return n.id
    }

    /** Places a ready node (its own x/y relative to this component) inside [parent]. */
    fun node(n: Node, x: Float, y: Float, parent: String?): String = add(n.copy(x = o.x + x, y = o.y + y, parentId = parent))

    /** Open or closed vector from a path drawn in local coordinates. */
    fun path(name: String, x: Float, y: Float, parent: String?, p: Path, fill: Long? = null, stroke: StrokeStyle? = null, closed: Boolean = fill != null): String {
        val b = p.getBounds()
        return add(Node(
            newId(), NodeType.PATH, name, parent, o.x + x + b.left, o.y + y + b.top, b.width.coerceAtLeast(0.01f), b.height.coerceAtLeast(0.01f),
            segs = p.toSegs(Offset(b.left, b.top)), closed = closed, fills = listOfNotNull(fill?.let { Fill(it) }), strokes = listOfNotNull(stroke),
        ))
    }

    /** Open polyline from points (local to the component) — exact geometry, no platform path conversion. */
    fun poly(name: String, pts: List<Offset>, parent: String?, stroke: StrokeStyle): String {
        val minX = pts.minOf { it.x }; val minY = pts.minOf { it.y }
        val maxX = pts.maxOf { it.x }; val maxY = pts.maxOf { it.y }
        return add(Node(
            newId(), NodeType.PATH, name, parent, o.x + minX, o.y + minY, (maxX - minX).coerceAtLeast(0.01f), (maxY - minY).coerceAtLeast(0.01f),
            points = pts.map { Pt(it.x - minX, it.y - minY) }, closed = false, strokes = listOf(stroke),
        ))
    }

    fun frame(
        name: String, x: Float, y: Float, w: Float, h: Float, parent: String? = null,
        fill: Long? = null, radius: Float = 0f, stroke: StrokeStyle? = null, layout: AutoLayout? = null,
        effects: List<Effect> = emptyList(), clip: Boolean = false,
    ) = add(Node(
        newId(), NodeType.FRAME, name, parent, o.x + x, o.y + y, w, h,
        fills = listOfNotNull(fill?.let { Fill(it) }), strokes = listOfNotNull(stroke), cornerRadius = radius,
        layout = layout, effects = effects, clip = clip,
    ))

    fun rect(name: String, x: Float, y: Float, w: Float, h: Float, parent: String?, fill: Long, radius: Float = 0f, stroke: StrokeStyle? = null) =
        add(Node(newId(), NodeType.RECT, name, parent, o.x + x, o.y + y, w, h, fills = listOf(Fill(fill)), strokes = listOfNotNull(stroke), cornerRadius = radius))

    fun ring(name: String, x: Float, y: Float, d: Float, parent: String?, stroke: StrokeStyle, fill: Long? = null) =
        add(Node(newId(), NodeType.ELLIPSE, name, parent, o.x + x, o.y + y, d, d, fills = listOfNotNull(fill?.let { Fill(it) }), strokes = listOf(stroke)))

    fun dot(name: String, x: Float, y: Float, d: Float, parent: String?, fill: Long) =
        add(Node(newId(), NodeType.ELLIPSE, name, parent, o.x + x, o.y + y, d, d, fills = listOf(Fill(fill))))

    fun text(
        name: String, x: Float, y: Float, text: String, parent: String?, size: Float = 14f, weight: Int = 500,
        color: Long = M3.onSurface, width: Float? = null, align: TextAlignment = TextAlignment.LEFT,
    ) = add(Node(
        newId(), NodeType.TEXT, name, parent, o.x + x, o.y + y, width ?: 10f, size * 1.4f,
        text = text, fontSize = size, fontWeight = weight, font = FontKind.ROBOTO, fills = listOf(Fill(color)),
        autoWidth = width == null, textAlign = align, letterSpacing = if (size <= 14f) 0.1f else 0f,
    ))

    fun icon(v: ImageVector, x: Float, y: Float, parent: String?, color: Long, size: Float = 24f): String {
        val path = Path()
        fun walk(g: VectorGroup) {
            g.forEach { c ->
                when (c) {
                    is VectorPath -> path.addPath(androidx.compose.ui.graphics.vector.PathParser().addPathNodes(c.pathData).toPath())
                    is VectorGroup -> walk(c)
                }
            }
        }
        walk(v.root)
        val k = size / v.viewportWidth
        val segs = path.toSegs(Offset.Zero).scaled(k, k)
        return add(Node(
            newId(), NodeType.PATH, "Icon / " + v.name.substringAfterLast('.'), parent, o.x + x, o.y + y, size, size,
            segs = segs, closed = true, fills = listOf(Fill(color)),
        ))
    }
}

private fun hug(dir: LayoutDirection = LayoutDirection.HORIZONTAL, gap: Float = 8f, ph: Float = 24f, pv: Float = 10f) =
    AutoLayout(direction = dir, gap = gap, paddingH = ph, paddingV = pv, align = LayoutAlign.CENTER, hug = true)

private fun item(key: String, cat: LibCategory, en: String, ru: String, noteEn: String, noteRu: String, build: B.() -> Unit) =
    LibItem(key, cat, { tr(en, ru) }, { tr(noteEn, noteRu) }, { o -> B(o).apply(build).nodes })


/** Fixed-size auto layout row/column (Figma "Fixed" on both axes), children centred across. */
private fun fixedLay(dir: LayoutDirection = LayoutDirection.HORIZONTAL, gap: Float = 0f, ph: Float = 0f, pv: Float = 0f, align: LayoutAlign = LayoutAlign.CENTER) =
    AutoLayout(direction = dir, gap = gap, paddingH = ph, paddingV = pv, align = align, hug = false, justify = LayoutAlign.CENTER)

/** Width fixed, height hugging the content (a card, a dialog, a banner). */
private fun fixedW(dir: LayoutDirection = LayoutDirection.VERTICAL, gap: Float = 0f, ph: Float = 0f, pv: Float = 0f, align: LayoutAlign = LayoutAlign.START) =
    AutoLayout(direction = dir, gap = gap, paddingH = ph, paddingV = pv, align = align, hug = false, hugW = false, hugH = true)

/** Makes the layer [id] fill its auto layout frame (Figma "Fill container") along width and/or height. */
internal fun B.fill(id: String, w: Boolean = true, h: Boolean = false) {
    val i = nodes.indexOfLast { it.id == id }
    if (i >= 0) nodes[i] = nodes[i].copy(fillW = w || nodes[i].fillW, fillH = h || nodes[i].fillH)
}

/** An M3 icon button: 48 × 48 target, 24 dp icon that never squashes. */
internal fun B.iconButton(v: ImageVector, parent: String?, color: Long = M3.onSurfaceVariant, bg: Long? = null): String {
    val f = frame("Icon button", 0f, 0f, 48f, 48f, parent, fill = bg, radius = 24f, layout = fixedLay())
    icon(v, 0f, 0f, f, color)
    return f
}

/** Empty layer that takes the free space in a row (pushes what follows to the end). */
/** Takes [id] out of its frame's auto layout (Figma "Absolute position"): a floating label, a notch. */
internal fun B.absolute(id: String) {
    val i = nodes.indexOfLast { it.id == id }
    if (i >= 0) nodes[i] = nodes[i].copy(absolute = true)
}

/** M3 text button: 40 dp tall, 12 dp side padding, Label large in primary. */
internal fun B.textButton(label: String, parent: String, name: String, color: Long = M3.primary): String {
    val b = frame("Text button", 0f, 0f, 10f, 40f, parent, radius = 20f, layout = hug(ph = 12f, pv = 10f))
    text(name, 0f, 0f, label, b, 14f, 500, color)
    return b
}

/** M3 filled button: 40 dp tall, 24 dp side padding. */
internal fun B.filledButton(label: String, parent: String): String {
    val b = frame("Button", 0f, 0f, 10f, 40f, parent, fill = M3.primary, radius = 20f, layout = hug(ph = 24f, pv = 10f))
    text("Label", 0f, 0f, label, b, 14f, 500, M3.onPrimary)
    return b
}

internal fun B.spacerFixed(parent: String, w: Float): String = frame("Gap", 0f, 0f, w, 1f, parent)

internal fun B.spacer(parent: String): String { val id = frame("Spacer", 0f, 0f, 1f, 1f, parent); fill(id); return id }

// ------------------------------------------------------------------ the catalogue

private fun B.button(name: String, label: String, fill: Long?, fg: Long, stroke: StrokeStyle? = null, icon: ImageVector? = null, elevated: Boolean = false, ph: Float = 24f) {
    val f = frame(name, 0f, 0f, 100f, 40f, fill = fill, radius = 20f, stroke = stroke, layout = hug(gap = 8f, ph = if (icon != null) ph - 8f else ph, pv = 10f), effects = if (elevated) elevation(1) else emptyList())
    if (icon != null) icon(icon, 0f, 0f, f, fg, 18f)
    text("Label", 0f, 0f, label, f, 14f, 500, fg)
}

private val StaticLibrary: List<LibItem> = listOf(
    // Buttons
    item("btn-filled", LibCategory.BUTTONS, "Filled button", "Заливная кнопка", "Primary action", "Главное действие") {
        button("Filled button", tr("Continue", "Продолжить"), M3.primary, M3.onPrimary)
    },
    item("btn-tonal", LibCategory.BUTTONS, "Tonal button", "Тональная кнопка", "Secondary action", "Второстепенное действие") {
        button("Tonal button", tr("Save draft", "Черновик"), M3.secondaryContainer, M3.onSecondaryContainer)
    },
    item("btn-outlined", LibCategory.BUTTONS, "Outlined button", "Контурная кнопка", "Medium emphasis", "Средний акцент") {
        button("Outlined button", tr("Cancel", "Отмена"), null, M3.onSurfaceVariant, StrokeStyle(M3.outlineVariant, 1f, align = 1))
    },
    item("btn-elevated", LibCategory.BUTTONS, "Elevated button", "Приподнятая кнопка", "On busy backgrounds", "На пёстром фоне") {
        button("Elevated button", tr("Add to cart", "В корзину"), M3.surfaceLow, M3.primary, elevated = true)
    },
    item("btn-text", LibCategory.BUTTONS, "Text button", "Текстовая кнопка", "Lowest emphasis", "Минимальный акцент") {
        button("Text button", tr("Learn more", "Подробнее"), null, M3.primary, ph = 12f)
    },
    item("btn-icon", LibCategory.BUTTONS, "Button with icon", "Кнопка с иконкой", "Icon + label", "Иконка и подпись") {
        button("Icon button", tr("Compose", "Написать"), M3.primary, M3.onPrimary, icon = Icons.Outlined.Edit)
    },
    item("icon-buttons", LibCategory.BUTTONS, "Icon buttons", "Кнопки-иконки", "Standard · filled · tonal · outlined", "Обычная · заливная · тональная · контурная") {
        val row = frame("Icon buttons", 0f, 0f, 10f, 10f, layout = hug(gap = 8f, ph = 0f, pv = 0f))
        val styles = listOf<Pair<Long?, Long>>(null to M3.onSurfaceVariant, M3.primary to M3.onPrimary, M3.secondaryContainer to M3.onSecondaryContainer, null to M3.onSurfaceVariant)
        styles.forEachIndexed { i, (bg, fg) ->
            val f = frame("Icon button", 0f, 0f, 40f, 40f, row, fill = bg, radius = 20f, stroke = if (i == 3) StrokeStyle(M3.outlineVariant, 1f, align = 1) else null, layout = hug(ph = 8f, pv = 8f))
            icon(Icons.Outlined.FavoriteBorder, 0f, 0f, f, fg)
        }
    },
    item("connected", LibCategory.BUTTONS, "Connected button group", "Соединённые кнопки", "M3 Expressive", "M3 Expressive") {
        val row = frame("Button group", 0f, 0f, 10f, 10f, layout = hug(gap = 2f, ph = 0f, pv = 0f))
        val labels = listOf(tr("Day", "День"), tr("Week", "Неделя"), tr("Month", "Месяц"))
        labels.forEachIndexed { i, l ->
            val sel = i == 1
            val f = frame(l, 0f, 0f, 10f, 40f, row, fill = if (sel) M3.primary else M3.surfaceHigh, radius = 20f, layout = hug(gap = 8f, ph = 16f, pv = 10f))
            val node = nodes.last()
            nodes[nodes.lastIndex] = node.copy(cornerRadii = listOf(if (i == 0) 20f else 8f, if (i == labels.lastIndex) 20f else 8f, if (i == labels.lastIndex) 20f else 8f, if (i == 0) 20f else 8f))
            if (sel) icon(Icons.Outlined.Check, 0f, 0f, f, M3.onPrimary, 18f)
            text("Label", 0f, 0f, l, f, 14f, 500, if (sel) M3.onPrimary else M3.onSurfaceVariant)
        }
    },
    item("segmented", LibCategory.BUTTONS, "Segmented button", "Сегментированная кнопка", "Pick one option", "Выбор одного варианта") {
        val row = frame("Segmented button", 0f, 0f, 10f, 10f, radius = 20f, stroke = StrokeStyle(M3.outline, 1f, align = 1), layout = hug(gap = 0f, ph = 0f, pv = 0f), clip = true)
        listOf(tr("Songs", "Песни"), tr("Albums", "Альбомы"), tr("Artists", "Артисты")).forEachIndexed { i, l ->
            val sel = i == 0
            if (i > 0) rect("Divider", 0f, 0f, 1f, 40f, row, M3.outline)
            val f = frame(l, 0f, 0f, 10f, 40f, row, fill = if (sel) M3.secondaryContainer else null, layout = hug(gap = 8f, ph = 16f, pv = 10f))
            if (sel) icon(Icons.Outlined.Check, 0f, 0f, f, M3.onSecondaryContainer, 18f)
            text("Label", 0f, 0f, l, f, 14f, 500, if (sel) M3.onSecondaryContainer else M3.onSurface)
        }
    },
    // FAB
    item("fab", LibCategory.FAB, "FAB", "FAB", "Main screen action", "Главное действие экрана") {
        val f = frame("FAB", 0f, 0f, 56f, 56f, fill = M3.primaryContainer, radius = 16f, layout = hug(ph = 16f, pv = 16f), effects = elevation(3))
        icon(Icons.Outlined.Add, 0f, 0f, f, M3.onPrimaryContainer)
    },
    item("fab-small", LibCategory.FAB, "Small FAB", "Малая FAB", "Compact screens", "Для тесных экранов") {
        val f = frame("Small FAB", 0f, 0f, 40f, 40f, fill = M3.secondaryContainer, radius = 12f, layout = hug(ph = 8f, pv = 8f), effects = elevation(3))
        icon(Icons.Outlined.Edit, 0f, 0f, f, M3.onSecondaryContainer)
    },
    item("fab-large", LibCategory.FAB, "Large FAB", "Большая FAB", "Prominent action", "Заметное действие") {
        val f = frame("Large FAB", 0f, 0f, 96f, 96f, fill = M3.primaryContainer, radius = 28f, layout = hug(ph = 30f, pv = 30f), effects = elevation(3))
        icon(Icons.Outlined.Add, 0f, 0f, f, M3.onPrimaryContainer, 36f)
    },
    item("fab-extended", LibCategory.FAB, "Extended FAB", "Расширенная FAB", "Icon with a label", "Иконка с подписью") {
        val f = frame("Extended FAB", 0f, 0f, 10f, 56f, fill = M3.primaryContainer, radius = 16f, layout = hug(gap = 12f, ph = 16f, pv = 16f), effects = elevation(3))
        icon(Icons.Outlined.Edit, 0f, 0f, f, M3.onPrimaryContainer)
        text("Label", 0f, 0f, tr("Compose", "Написать"), f, 16f, 500, M3.onPrimaryContainer)
    },
    // Chips
    item("chip-assist", LibCategory.CHIPS, "Assist chip", "Чип-подсказка", "Smart shortcut", "Быстрое действие") {
        val f = frame("Assist chip", 0f, 0f, 10f, 32f, radius = 8f, stroke = StrokeStyle(M3.outlineVariant, 1f, align = 1), layout = hug(gap = 8f, ph = 8f, pv = 6f))
        icon(Icons.Outlined.Share, 0f, 0f, f, M3.primary, 18f)
        text("Label", 0f, 0f, tr("Share", "Поделиться"), f, 14f, 500, M3.onSurface)
    },
    item("chip-filter", LibCategory.CHIPS, "Filter chips", "Чипы-фильтры", "Selected and not", "Выбранный и обычный") {
        val row = frame("Filter chips", 0f, 0f, 10f, 10f, layout = hug(gap = 8f, ph = 0f, pv = 0f))
        val a = frame("Filter chip · selected", 0f, 0f, 10f, 32f, row, fill = M3.secondaryContainer, radius = 8f, layout = hug(gap = 8f, ph = 8f, pv = 6f))
        icon(Icons.Outlined.Check, 0f, 0f, a, M3.onSecondaryContainer, 18f)
        text("Label", 0f, 0f, tr("Design", "Дизайн"), a, 14f, 500, M3.onSecondaryContainer)
        val b = frame("Filter chip", 0f, 0f, 10f, 32f, row, radius = 8f, stroke = StrokeStyle(M3.outlineVariant, 1f, align = 1), layout = hug(gap = 8f, ph = 16f, pv = 6f))
        text("Label", 0f, 0f, tr("Mobile", "Мобильные"), b, 14f, 500, M3.onSurfaceVariant)
    },
    item("chip-input", LibCategory.CHIPS, "Input chip", "Чип ввода", "Entered value", "Введённое значение") {
        val f = frame("Input chip", 0f, 0f, 10f, 32f, radius = 8f, stroke = StrokeStyle(M3.outlineVariant, 1f, align = 1), layout = hug(gap = 8f, ph = 12f, pv = 6f))
        text("Label", 0f, 0f, "anna@mail.com", f, 14f, 500, M3.onSurfaceVariant)
        icon(Icons.Outlined.Close, 0f, 0f, f, M3.onSurfaceVariant, 18f)
    },
    item("chip-suggestion", LibCategory.CHIPS, "Suggestion chip", "Чип-предложение", "Dynamic suggestion", "Подсказка ответа") {
        val f = frame("Suggestion chip", 0f, 0f, 10f, 32f, radius = 8f, stroke = StrokeStyle(M3.outlineVariant, 1f, align = 1), layout = hug(gap = 8f, ph = 16f, pv = 6f))
        text("Label", 0f, 0f, tr("Sounds good!", "Звучит отлично!"), f, 14f, 500, M3.onSurfaceVariant)
    },
    // Selection
    item("checkbox", LibCategory.SELECTION, "Checkboxes", "Флажки", "Checked and empty", "Отмечен и пуст") {
        val col = frame("Checkboxes", 0f, 0f, 10f, 10f, layout = hug(LayoutDirection.VERTICAL, gap = 4f, ph = 0f, pv = 0f).copy(align = LayoutAlign.START))
        listOf(true to tr("Remember me", "Запомнить меня"), false to tr("Send me news", "Присылать новости")).forEach { (on, l) ->
            val row = frame("Checkbox", 0f, 0f, 10f, 10f, col, layout = hug(gap = 12f, ph = 11f, pv = 11f))
            val box = frame("Box", 0f, 0f, 18f, 18f, row, fill = if (on) M3.primary else null, radius = 2f, stroke = if (on) null else StrokeStyle(M3.onSurfaceVariant, 2f, align = 1), layout = if (on) hug(ph = 0f, pv = 0f) else null)
            if (on) icon(Icons.Outlined.Check, 0f, 0f, box, M3.onPrimary, 18f)
            text("Label", 0f, 0f, l, row, 16f, 400, M3.onSurface)
        }
    },
    item("radio", LibCategory.SELECTION, "Radio buttons", "Переключатели", "One of several", "Один из нескольких") {
        val col = frame("Radio group", 0f, 0f, 10f, 10f, layout = hug(LayoutDirection.VERTICAL, gap = 4f, ph = 0f, pv = 0f).copy(align = LayoutAlign.START))
        listOf(true to tr("Light", "Светлая"), false to tr("Dark", "Тёмная")).forEach { (on, l) ->
            val row = frame("Radio", 0f, 0f, 10f, 10f, col, layout = hug(gap = 12f, ph = 10f, pv = 10f))
            val ring = frame("Ring", 0f, 0f, 20f, 20f, row, radius = 10f, stroke = StrokeStyle(if (on) M3.primary else M3.onSurfaceVariant, 2f, align = 1), layout = if (on) hug(ph = 5f, pv = 5f) else null)
            if (on) dot("Dot", 0f, 0f, 10f, ring, M3.primary)
            text("Label", 0f, 0f, l, row, 16f, 400, M3.onSurface)
        }
    },
    item("switch", LibCategory.SELECTION, "Switches", "Выключатели", "On and off", "Вкл. и выкл.") {
        val row = frame("Switches", 0f, 0f, 10f, 10f, layout = hug(gap = 16f, ph = 0f, pv = 0f))
        val on = frame("Switch · on", 0f, 0f, 52f, 32f, row, fill = M3.primary, radius = 16f)
        dot("Handle", 24f, 4f, 24f, on, M3.onPrimary)
        val offF = frame("Switch · off", 0f, 0f, 52f, 32f, row, fill = M3.surfaceHighest, radius = 16f, stroke = StrokeStyle(M3.outline, 2f, align = 1))
        dot("Handle", 8f, 8f, 16f, offF, M3.outline)
    },
    item("slider", LibCategory.SELECTION, "Slider", "Слайдер", "Pick a value", "Выбор значения") {
        val f = frame("Slider", 0f, 0f, 240f, 44f)
        rect("Active track", 0f, 16f, 112f, 16f, f, M3.primary, 8f)
        rect("Handle", 118f, 2f, 4f, 40f, f, M3.primary, 2f)
        rect("Inactive track", 128f, 16f, 112f, 16f, f, M3.secondaryContainer, 8f)
        dot("Stop", 232f, 22f, 4f, f, M3.primary)
    },
    // Inputs
    item("tf-filled", LibCategory.INPUTS, "Filled text field", "Заполненное поле", "Label, value, indicator", "Подпись, значение, линия") {
        // Filled text field: 56 dp, 4 dp top corners, label (Body small) over value (Body large), 2 dp active indicator
        val f = frame("Filled text field", 0f, 0f, 280f, 56f, fill = M3.surfaceHighest, layout = fixedLay(LayoutDirection.VERTICAL, align = LayoutAlign.START))
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(4f, 4f, 0f, 0f))
        val c = frame("Content", 0f, 0f, 280f, 54f, f, layout = fixedLay(LayoutDirection.VERTICAL, gap = 0f, ph = 16f, align = LayoutAlign.START).copy(justify = LayoutAlign.CENTER)); fill(c, w = true, h = true)
        fill(text("Label", 0f, 0f, tr("Email", "Почта"), c, 12f, 400, M3.primary, width = 248f))
        fill(text("Value", 0f, 0f, "anna@mail.com", c, 16f, 400, M3.onSurface, width = 248f))
        fill(rect("Indicator", 0f, 0f, 280f, 2f, f, M3.primary))
    },
    item("tf-outlined", LibCategory.INPUTS, "Outlined text field", "Контурное поле", "With a floating label", "С плавающей подписью") {
        // Outlined text field: 56 dp, 4 dp corners, 1 dp outline; the label floats over the outline's notch (Body small 12)
        val f = frame("Outlined text field", 0f, 0f, 280f, 56f, radius = 4f, stroke = StrokeStyle(M3.outline, 1f, align = 1), clip = false,
            layout = AutoLayout(LayoutDirection.HORIZONTAL, 16f, 16f, 0f, LayoutAlign.CENTER, hug = false))
        fill(text("Value", 0f, 0f, tr("Anna Smirnova", "Анна Смирнова"), f, 16f, 400, M3.onSurface, width = 248f))
        absolute(rect("Label background", 12f, -8f, 4f + 40f, 16f, f, M3.surface))
        absolute(text("Label", 16f, -9f, tr("Name", "Имя"), f, 12f, 400, M3.onSurfaceVariant))
    },
    item("search", LibCategory.INPUTS, "Search bar", "Строка поиска", "Full-width search", "Поиск во всю ширину") {
        // M3 search bar: 56 dp, full radius, 16 dp leading / trailing padding; the hint fills the middle
        val f = frame("Search bar", 0f, 0f, 360f, 56f, fill = M3.surfaceHigh, radius = 28f, layout = fixedLay(gap = 4f, ph = 4f))
        iconButton(Icons.Outlined.Menu, f, M3.onSurface)
        fill(text("Hint", 0f, 0f, tr("Search messages", "Поиск сообщений"), f, 16f, 400, M3.onSurfaceVariant, width = 200f))
        iconButton(Icons.Outlined.Mic, f)
        val av = frame("Avatar", 0f, 0f, 48f, 48f, f, layout = fixedLay())
        dot("Avatar", 0f, 0f, 30f, av, M3.primaryContainer)
    },
    // Navigation
    item("topbar", LibCategory.NAVIGATION, "Top app bar", "Верхняя панель", "Title and actions", "Заголовок и действия") {
        // Small top app bar: 64 dp, 4 dp side padding, 48 dp icon buttons, title fills the middle (Title large 22)
        val f = frame("Top app bar", 0f, 0f, 412f, 64f, fill = M3.surface, layout = fixedLay(gap = 4f, ph = 4f))
        iconButton(Icons.AutoMirrored.Outlined.ArrowBack, f, M3.onSurface)
        fill(text("Title", 0f, 0f, tr("Messages", "Сообщения"), f, 22f, 400, M3.onSurface, width = 200f))
        iconButton(Icons.Outlined.Search, f)
        iconButton(Icons.Outlined.MoreVert, f)
    },
    item("topbar-large", LibCategory.NAVIGATION, "Large top app bar", "Большая верхняя панель", "Big headline", "Крупный заголовок") {
        // Large top app bar: 152 dp — a 64 dp row of actions, the headline (Headline medium 28) 28 dp above the bottom
        val f = frame("Large top app bar", 0f, 0f, 412f, 152f, fill = M3.surface, layout = fixedLay(LayoutDirection.VERTICAL, align = LayoutAlign.START).copy(spaceBetween = true, paddingV = 0f))
        val row = frame("Actions", 0f, 0f, 412f, 64f, f, layout = fixedLay(gap = 4f, ph = 4f)); fill(row)
        iconButton(Icons.Outlined.Menu, row, M3.onSurface)
        spacer(row)
        iconButton(Icons.Outlined.Notifications, row)
        val hb = frame("Headline", 0f, 0f, 412f, 64f, f, layout = fixedLay(ph = 16f, align = LayoutAlign.START).copy(direction = LayoutDirection.VERTICAL, justify = LayoutAlign.START)); fill(hb)
        fill(text("Headline", 0f, 0f, tr("Good morning", "Доброе утро"), hb, 28f, 400, M3.onSurface, width = 380f))
    },
    item("navbar", LibCategory.NAVIGATION, "Navigation bar", "Панель навигации", "3–5 destinations", "3–5 разделов") {
        // Navigation bar: 80 dp; each destination fills an equal share — 64 × 32 indicator, 24 dp icon, Label medium 12
        val f = frame("Navigation bar", 0f, 0f, 412f, 80f, fill = M3.surfaceContainer, layout = fixedLay(gap = 8f, ph = 8f))
        val items = listOf(Icons.Outlined.Home to tr("Home", "Главная"), Icons.Outlined.Search to tr("Search", "Поиск"), Icons.Outlined.Notifications to tr("Alerts", "Уведомл."), Icons.Outlined.Person to tr("Profile", "Профиль"))
        items.forEachIndexed { i, (ic, l) ->
            val sel = i == 0
            val d = frame(l, 0f, 0f, 90f, 80f, f, layout = fixedLay(LayoutDirection.VERTICAL, gap = 4f, pv = 12f).copy(justify = LayoutAlign.START)); fill(d, w = true, h = true)
            val ind = frame("Active indicator", 0f, 0f, 64f, 32f, d, fill = if (sel) M3.secondaryContainer else null, radius = 16f, layout = fixedLay())
            icon(ic, 0f, 0f, ind, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant)
            text("Label", 0f, 0f, l, d, 12f, if (sel) 700 else 500, if (sel) M3.secondary else M3.onSurfaceVariant, width = 90f, align = TextAlignment.CENTER).also { fill(it) }
        }
    },
    item("rail", LibCategory.NAVIGATION, "Navigation rail", "Боковая навигация", "Tablets and desktop", "Планшеты и ПК") {
        // Navigation rail: 96 dp wide; FAB on top, destinations below (56 × 32 indicator, 24 dp icon, Label medium 12, 4 dp apart)
        val f = frame("Navigation rail", 0f, 0f, 96f, 360f, fill = M3.surface, layout = fixedLay(LayoutDirection.VERTICAL, gap = 12f, pv = 44f).copy(justify = LayoutAlign.START, paddingV = 16f))
        val slot = frame("FAB slot", 0f, 0f, 96f, 76f, f, layout = fixedLay(LayoutDirection.VERTICAL).copy(justify = LayoutAlign.START))
        val fab = frame("FAB", 0f, 0f, 56f, 56f, slot, fill = M3.primaryContainer, radius = 16f, layout = fixedLay())
        icon(Icons.Outlined.Edit, 0f, 0f, fab, M3.onPrimaryContainer)
        val items = listOf(Icons.Outlined.Home to tr("Home", "Главная"), Icons.Outlined.Star to tr("Saved", "Избранное"), Icons.Outlined.Settings to tr("Settings", "Настройки"))
        items.forEachIndexed { i, (ic, l) ->
            val sel = i == 0
            val cell = frame("Item", 0f, 0f, 96f, 56f, f, layout = hug(LayoutDirection.VERTICAL, gap = 4f, ph = 0f, pv = 0f))
            nodes[nodes.lastIndex] = nodes.last().copy(layout = nodes.last().layout!!.copy(hugW = false), w = 96f)
            val ind = frame("Indicator", 0f, 0f, 56f, 32f, cell, fill = if (sel) M3.secondaryContainer else null, radius = 16f, layout = fixedLay())
            icon(ic, 0f, 0f, ind, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant)
            text("Label", 0f, 0f, l, cell, 12f, if (sel) 700 else 500, if (sel) M3.secondary else M3.onSurfaceVariant)
        }
    },
    item("tabs", LibCategory.NAVIGATION, "Tabs", "Вкладки", "Primary tabs", "Основные вкладки") {
        // Primary tabs: 48 dp, equal-width tabs, 3 dp indicator as wide as the label with rounded top corners
        val f = frame("Tabs", 0f, 0f, 360f, 49f, fill = M3.surface, layout = fixedLay(LayoutDirection.VERTICAL, align = LayoutAlign.START))
        val row = frame("Tab row", 0f, 0f, 360f, 48f, f, layout = fixedLay()); fill(row)
        val labels = listOf(tr("Flights", "Рейсы"), tr("Trips", "Поездки"), tr("Explore", "Обзор"))
        labels.forEachIndexed { i, l ->
            val sel = i == 0
            val t = frame("Tab", 0f, 0f, 120f, 48f, row, layout = fixedLay(LayoutDirection.VERTICAL).copy(justify = LayoutAlign.END)); fill(t, w = true, h = true)
            val inner = frame("Content", 0f, 0f, 10f, 48f, t, layout = AutoLayout(LayoutDirection.VERTICAL, 11f, 0f, 14f, LayoutAlign.CENTER, hug = true).copy(paddingV = 0f))
            text("Label", 0f, 0f, l, inner, 14f, 500, if (sel) M3.primary else M3.onSurfaceVariant)
            val ind = rect("Indicator", 0f, 0f, 48f, 3f, inner, if (sel) M3.primary else 0x00000000)
            nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(3f, 3f, 0f, 0f), fillW = true)
        }
        fill(rect("Divider", 0f, 0f, 360f, 1f, f, M3.surfaceHighest))
    },
    item("bottom-app-bar", LibCategory.NAVIGATION, "Bottom app bar", "Нижняя панель", "Actions and FAB", "Действия и FAB") {
        // Bottom app bar: 80 dp, up to four 48 dp actions on the left, the FAB (elevation 0, in the bar) on the right
        val f = frame("Bottom app bar", 0f, 0f, 412f, 80f, fill = M3.surfaceContainer, layout = fixedLay(gap = 0f, ph = 4f).copy(paddingH = 4f))
        listOf(Icons.Outlined.Check, Icons.Outlined.Edit, Icons.Outlined.Mic, Icons.Outlined.Share).forEach { iconButton(it, f) }
        spacer(f)
        val wrap = frame("FAB slot", 0f, 0f, 68f, 56f, f, layout = fixedLay().copy(justify = LayoutAlign.START))
        val fab = frame("FAB", 0f, 0f, 56f, 56f, wrap, fill = M3.primaryContainer, radius = 16f, layout = fixedLay())
        icon(Icons.Outlined.Add, 0f, 0f, fab, M3.onPrimaryContainer)
    },
    // Containment
    item("card-elevated", LibCategory.CONTAINMENT, "Elevated card", "Приподнятая карточка", "Content with a shadow", "Контент с тенью") {
        // Elevated card: surface container low, 12 dp corners, elevation 1; 16 dp padding, content stacks and hugs
        val f = frame("Elevated card", 0f, 0f, 280f, 152f, fill = M3.surfaceLow, radius = 12f, effects = elevation(1), layout = fixedW(gap = 8f, ph = 16f, pv = 16f))
        fill(text("Title", 0f, 0f, tr("Weekend in Kazan", "Выходные в Казани"), f, 22f, 400, M3.onSurface, width = 248f))
        fill(text("Body", 0f, 0f, tr("Two days, three museums and a lot of tea.", "Два дня, три музея и много чая."), f, 14f, 400, M3.onSurfaceVariant, width = 248f))
        val actions = frame("Actions", 0f, 0f, 248f, 48f, f, layout = AutoLayout(LayoutDirection.HORIZONTAL, 8f, 0f, 0f, LayoutAlign.CENTER, hug = false, justify = LayoutAlign.END, hugW = false, hugH = true).copy(paddingV = 0f))
        nodes[nodes.lastIndex] = nodes.last().copy(layout = nodes.last().layout!!.copy(paddingV = 4f)); fill(actions)
        filledButton(tr("Book", "Забронировать"), actions)
    },
    item("card-filled", LibCategory.CONTAINMENT, "Filled card", "Заливная карточка", "Subtle container", "Спокойный контейнер") {
        // Filled card: surface container highest, 12 dp corners, no shadow
        val f = frame("Filled card", 0f, 0f, 280f, 120f, fill = M3.surfaceHighest, radius = 12f, layout = fixedW(gap = 12f, ph = 16f, pv = 16f))
        val head = frame("Header", 0f, 0f, 248f, 40f, f, layout = AutoLayout(LayoutDirection.HORIZONTAL, 12f, 0f, 0f, LayoutAlign.CENTER, hug = false, hugW = false, hugH = true)); fill(head)
        dot("Avatar", 0f, 0f, 40f, head, M3.primaryContainer)
        val t = frame("Text", 0f, 0f, 196f, 40f, head, layout = AutoLayout(LayoutDirection.VERTICAL, 2f, 0f, 0f, LayoutAlign.START, hug = false, hugW = false, hugH = true)); fill(t)
        fill(text("Title", 0f, 0f, tr("Anna Smirnova", "Анна Смирнова"), t, 16f, 500, M3.onSurface, width = 196f))
        fill(text("Subtitle", 0f, 0f, tr("Product designer", "Продуктовый дизайнер"), t, 14f, 400, M3.onSurfaceVariant, width = 196f))
        fill(text("Body", 0f, 0f, tr("Sent you a new mockup.", "Прислала новый макет."), f, 14f, 400, M3.onSurfaceVariant, width = 248f))
    },
    item("card-outlined", LibCategory.CONTAINMENT, "Outlined card", "Контурная карточка", "Separated by a border", "Отделена рамкой") {
        // Outlined card: surface, 1 dp outline variant, 12 dp corners; the media spans the width, text below with 16 dp padding
        val f = frame("Outlined card", 0f, 0f, 280f, 180f, fill = M3.surface, radius = 12f, stroke = StrokeStyle(M3.outlineVariant, 1f, align = 1), layout = fixedW(), clip = true)
        fill(rect("Media", 0f, 0f, 280f, 120f, f, M3.tertiaryContainer))
        val body = frame("Content", 0f, 0f, 280f, 60f, f, layout = fixedW(gap = 4f, ph = 16f, pv = 16f)); fill(body)
        fill(text("Title", 0f, 0f, tr("Material You", "Material You"), body, 16f, 500, M3.onSurface, width = 248f))
        fill(text("Body", 0f, 0f, tr("Personal, adaptive, expressive.", "Личный, гибкий, выразительный."), body, 14f, 400, M3.onSurfaceVariant, width = 248f))
    },
    item("list", LibCategory.CONTAINMENT, "List items", "Элементы списка", "Leading, text, trailing", "Иконка, текст, действие") {
        val col = frame("List", 0f, 0f, 360f, 10f, fill = M3.surface, layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 0f, 8f, LayoutAlign.START, true))
        listOf(tr("Inbox", "Входящие") to tr("24 new", "24 новых"), tr("Starred", "Избранное") to tr("Pinned chats", "Закреплённые"), tr("Archive", "Архив") to tr("Older than a month", "Старше месяца")).forEach { (t, sub) ->
            val row = frame("List item", 0f, 0f, 360f, 72f, col)
            dot("Avatar", 16f, 16f, 40f, row, M3.primaryContainer)
            text("Headline", 72f, 14f, t, row, 16f, 400, M3.onSurface)
            text("Supporting", 72f, 38f, sub, row, 14f, 400, M3.onSurfaceVariant)
            icon(Icons.Outlined.MoreVert, 320f, 24f, row, M3.onSurfaceVariant)
        }
    },
    item("dialog", LibCategory.CONTAINMENT, "Dialog", "Диалог", "Confirm a decision", "Подтверждение решения") {
        // Basic dialog: surface container high, 28 dp corners, 24 dp padding; headline (Headline small 24) 16 dp above the
        // body (Body medium), actions 24 dp below, right-aligned text buttons 8 dp apart
        val f = frame("Dialog", 0f, 0f, 312f, 196f, fill = M3.surfaceHigh, radius = 28f, effects = elevation(3), layout = fixedW(gap = 16f, ph = 24f, pv = 24f))
        fill(text("Headline", 0f, 0f, tr("Delete design?", "Удалить макет?"), f, 24f, 400, M3.onSurface, width = 264f))
        fill(text("Body", 0f, 0f, tr("It will be removed from this device. You can't undo this.", "Он будет удалён с устройства. Это нельзя отменить."), f, 14f, 400, M3.onSurfaceVariant, width = 264f))
        val a = frame("Actions", 0f, 0f, 264f, 48f, f, layout = AutoLayout(LayoutDirection.HORIZONTAL, 8f, 0f, 0f, LayoutAlign.CENTER, hug = false, justify = LayoutAlign.END, hugW = false, hugH = true)); fill(a)
        nodes[nodes.lastIndex] = nodes.last().copy(layout = nodes.last().layout!!.copy(paddingV = 4f))
        textButton(tr("Cancel", "Отмена"), a, "Cancel")
        textButton(tr("Delete", "Удалить"), a, "Confirm")
    },
    item("sheet", LibCategory.CONTAINMENT, "Bottom sheet", "Нижний лист", "Extra content from below", "Доп. содержимое снизу") {
        // Bottom sheet: surface container low, 28 dp top corners, elevation 1; drag handle 32 × 4 with 22 dp above and below
        val f = frame("Bottom sheet", 0f, 0f, 412f, 220f, fill = M3.surfaceLow, effects = elevation(1), layout = fixedW(align = LayoutAlign.CENTER, pv = 0f).copy(paddingV = 0f))
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(28f, 28f, 0f, 0f))
        val hz = frame("Handle zone", 0f, 0f, 412f, 48f, f, layout = fixedLay()); fill(hz)
        rect("Drag handle", 0f, 0f, 32f, 4f, hz, M3.onSurfaceVariant, 2f)
        val t = frame("Header", 0f, 0f, 412f, 40f, f, layout = fixedW(ph = 24f)); fill(t)
        fill(text("Title", 0f, 0f, tr("Share with", "Поделиться"), t, 22f, 400, M3.onSurface, width = 364f))
        val row = frame("Contacts", 0f, 0f, 412f, 96f, f, layout = AutoLayout(LayoutDirection.HORIZONTAL, 0f, 16f, 16f, LayoutAlign.START, hug = false, hugW = false, hugH = true).copy(spaceBetween = true)); fill(row)
        listOf(0xFFD0BCFF, 0xFFFFD8E4, 0xFFCCE8E7, 0xFFFFDDB3).forEachIndexed { i, c ->
            val col = frame("Contact", 0f, 0f, 72f, 80f, row, layout = hug(LayoutDirection.VERTICAL, gap = 8f, ph = 8f, pv = 0f))
            dot("Avatar", 0f, 0f, 56f, col, c)
            text("Name", 0f, 0f, listOf("Anna", "Ivan", "Olga", "Max")[i], col, 12f, 500, M3.onSurfaceVariant)
        }
    },
    item("divider", LibCategory.CONTAINMENT, "Divider", "Разделитель", "Groups content", "Разделяет группы") {
        // Divider: 1 dp outline variant; the line fills the width
        val f = frame("Divider", 0f, 0f, 320f, 17f, layout = fixedLay(LayoutDirection.VERTICAL))
        fill(rect("Line", 0f, 0f, 320f, 1f, f, M3.outlineVariant))
    },
    // Communication
    item("snackbar", LibCategory.COMMUNICATION, "Snackbar", "Снекбар", "Brief message", "Короткое сообщение") {
        // Snackbar: 48 dp, 4 dp corners, message (Body medium) fills, action is a text button in inverse primary
        val f = frame("Snackbar", 0f, 0f, 344f, 48f, fill = M3.inverseSurface, radius = 4f, effects = elevation(3), layout = fixedLay(gap = 4f).copy(paddingH = 0f))
        nodes[nodes.lastIndex] = nodes.last().copy(layout = nodes.last().layout!!.copy(paddingH = 0f))
        val m = frame("Message", 0f, 0f, 200f, 48f, f, layout = fixedLay(ph = 16f, align = LayoutAlign.START).copy(direction = LayoutDirection.VERTICAL, justify = LayoutAlign.CENTER)); fill(m)
        fill(text("Message", 0f, 0f, tr("Design archived", "Макет в архиве"), m, 14f, 400, M3.inverseOnSurface, width = 200f))
        val a = frame("Action", 0f, 0f, 10f, 40f, f, radius = 20f, layout = hug(ph = 12f, pv = 10f))
        text("Label", 0f, 0f, tr("Undo", "Отменить"), a, 14f, 500, M3.inversePrimary)
        spacerFixed(f, 8f)
    },
    item("badges", LibCategory.COMMUNICATION, "Badges", "Значки", "Counts and dots", "Счётчики и точки") {
        val row = frame("Badges", 0f, 0f, 10f, 10f, layout = hug(gap = 24f, ph = 4f, pv = 4f))
        val a = frame("Icon with badge", 0f, 0f, 32f, 28f, row, clip = false)
        icon(Icons.Outlined.Notifications, 0f, 4f, a, M3.onSurfaceVariant)
        val badge = frame("Badge", 12f, 0f, 10f, 16f, a, fill = M3.error, radius = 8f, layout = hug(ph = 4f, pv = 0f))
        text("Count", 0f, 0f, "3", badge, 11f, 500, 0xFFFFFFFF)
        val b = frame("Icon with dot", 0f, 0f, 28f, 28f, row, clip = false)
        icon(Icons.Outlined.Person, 0f, 4f, b, M3.onSurfaceVariant)
        dot("Dot", 18f, 2f, 6f, b, M3.error)
    },
    item("progress-linear", LibCategory.COMMUNICATION, "Linear progress", "Линейный прогресс", "Determinate", "С процентом") {
        val f = frame("Linear progress", 0f, 0f, 240f, 4f)
        rect("Indicator", 0f, 0f, 150f, 4f, f, M3.primary, 2f)
        rect("Track", 154f, 0f, 86f, 4f, f, M3.secondaryContainer, 2f)
    },
    item("progress-circular", LibCategory.COMMUNICATION, "Circular progress", "Круговой прогресс", "Loading indicator", "Индикатор загрузки") {
        val f = frame("Circular progress", 0f, 0f, 48f, 48f)
        ring("Track", 4f, 4f, 40f, f, StrokeStyle(M3.secondaryContainer, 4f))
        val arc = nodes.size
        ring("Indicator", 4f, 4f, 40f, f, StrokeStyle(M3.primary, 4f, dash = 88f, gap = 200f, round = true))
        nodes[arc] = nodes[arc].copy(rotation = -90f)
    },
    item("tooltip", LibCategory.COMMUNICATION, "Tooltips", "Подсказки", "Plain and rich", "Простая и подробная") {
        val col = frame("Tooltips", 0f, 0f, 10f, 10f, layout = hug(LayoutDirection.VERTICAL, gap = 16f, ph = 0f, pv = 0f).copy(align = LayoutAlign.START))
        val p = frame("Plain tooltip", 0f, 0f, 10f, 24f, col, fill = M3.inverseSurface, radius = 4f, layout = hug(ph = 8f, pv = 4f))
        text("Text", 0f, 0f, tr("Save to favorites", "В избранное"), p, 12f, 400, M3.inverseOnSurface)
        val r = frame("Rich tooltip", 0f, 0f, 260f, 112f, col, fill = M3.surfaceContainer, radius = 12f, effects = elevation(2))
        text("Title", 16f, 12f, tr("Auto layout", "Автолэйаут"), r, 14f, 500, M3.onSurfaceVariant)
        text("Body", 16f, 36f, tr("Children stack and resize with the frame.", "Дети выстраиваются и тянутся вместе с фреймом."), r, 14f, 400, M3.onSurfaceVariant, width = 228f)
        text("Action", 16f, 80f, tr("Learn more", "Подробнее"), r, 14f, 500, M3.primary)
    },
    item("banner", LibCategory.COMMUNICATION, "Info banner", "Информационный баннер", "Persistent notice", "Постоянное уведомление") {
        // Info banner: icon at a fixed 24 dp, text fills and wraps; the height follows the text
        val f = frame("Banner", 0f, 0f, 360f, 72f, fill = M3.secondaryContainer, radius = 16f, layout = fixedW(LayoutDirection.HORIZONTAL, gap = 16f, ph = 16f, pv = 16f, align = LayoutAlign.CENTER))
        icon(Icons.Outlined.Info, 0f, 0f, f, M3.onSecondaryContainer)
        fill(text("Text", 0f, 0f, tr("You're offline. Changes will sync later.", "Нет сети. Изменения синхронизируются позже."), f, 14f, 400, M3.onSecondaryContainer, width = 288f))
    },

    // ---------------------------------------------------------------- M3 Expressive
    item("m3e-button-sizes", LibCategory.EXPRESSIVE, "Button sizes", "Размеры кнопок", "XS · S · M · L · XL", "XS · S · M · L · XL") {
        val row = frame("Button sizes", 0f, 0f, 10f, 10f, layout = hug(gap = 12f, ph = 0f, pv = 0f))
        val specs = listOf(Triple(32f, 12f, 14f), Triple(40f, 16f, 14f), Triple(56f, 24f, 16f), Triple(96f, 48f, 24f), Triple(136f, 64f, 32f))
        listOf("XS", "S", "M", "L", "XL").forEachIndexed { i, l ->
            val (h, ph, fs) = specs[i]
            val f = frame("Button $l", 0f, 0f, 10f, h, row, fill = M3.primary, radius = h / 2f, layout = hug(ph = ph, pv = (h - fs * 1.2f) / 2f))
            text("Label", 0f, 0f, tr("Label", "Кнопка"), f, fs, 500, M3.onPrimary)
        }
    },
    item("m3e-square-buttons", LibCategory.EXPRESSIVE, "Square buttons", "Квадратные кнопки", "Shape morph · selected state", "Морфинг формы · выбранное") {
        val row = frame("Square buttons", 0f, 0f, 10f, 10f, layout = hug(gap = 12f, ph = 0f, pv = 0f))
        listOf(Triple(40f, 12f, 14f), Triple(56f, 16f, 16f), Triple(96f, 28f, 24f)).forEachIndexed { i, (h, r, fs) ->
            val f = frame("Square button", 0f, 0f, 10f, h, row, fill = if (i == 1) M3.secondaryContainer else M3.primary, radius = r, layout = hug(ph = h * 0.45f, pv = (h - fs * 1.2f) / 2f))
            text("Label", 0f, 0f, tr("Label", "Кнопка"), f, fs, 500, if (i == 1) M3.onSecondaryContainer else M3.onPrimary)
        }
    },
    item("m3e-toggle-buttons", LibCategory.EXPRESSIVE, "Toggle buttons", "Кнопки-переключатели", "Round when off, square when on", "Круглая — выкл., квадратная — вкл.") {
        val row = frame("Toggle buttons", 0f, 0f, 10f, 10f, layout = hug(gap = 12f, ph = 0f, pv = 0f))
        val on = frame("Toggle · on", 0f, 0f, 10f, 40f, row, fill = M3.primary, radius = 12f, layout = hug(gap = 8f, ph = 16f, pv = 10f))
        icon(Icons.Outlined.Check, 0f, 0f, on, M3.onPrimary, 18f)
        text("Label", 0f, 0f, tr("Following", "Подписка"), on, 14f, 500, M3.onPrimary)
        val off = frame("Toggle · off", 0f, 0f, 10f, 40f, row, fill = M3.surfaceContainer, radius = 20f, layout = hug(gap = 8f, ph = 16f, pv = 10f))
        icon(Icons.Outlined.Add, 0f, 0f, off, M3.onSurfaceVariant, 18f)
        text("Label", 0f, 0f, tr("Follow", "Подписаться"), off, 14f, 500, M3.onSurfaceVariant)
    },
    item("m3e-split", LibCategory.EXPRESSIVE, "Split button", "Разделённая кнопка", "Action + menu", "Действие и меню") {
        val row = frame("Split button", 0f, 0f, 10f, 10f, layout = hug(gap = 2f, ph = 0f, pv = 0f))
        val a = frame("Leading", 0f, 0f, 10f, 40f, row, fill = M3.primary, layout = hug(gap = 8f, ph = 16f, pv = 10f))
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(20f, 4f, 4f, 20f))
        icon(Icons.Outlined.Edit, 0f, 0f, a, M3.onPrimary, 18f)
        text("Label", 0f, 0f, tr("Edit", "Изменить"), a, 14f, 500, M3.onPrimary)
        val b = frame("Trailing", 0f, 0f, 10f, 40f, row, fill = M3.primary, layout = hug(ph = 12f, pv = 10f))
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(4f, 20f, 20f, 4f))
        icon(Icons.Outlined.KeyboardArrowDown, 0f, 0f, b, M3.onPrimary, 20f)
    },
    item("m3e-button-group", LibCategory.EXPRESSIVE, "Button group", "Группа кнопок", "Neighbours squeeze when pressed", "Соседи сжимаются при нажатии") {
        val row = frame("Button group", 0f, 0f, 10f, 10f, layout = hug(gap = 8f, ph = 0f, pv = 0f))
        listOf(Icons.Outlined.FormatBold to false, Icons.Outlined.FormatItalic to true, Icons.Outlined.FormatUnderlined to false).forEach { (ic, sel) ->
            val f = frame("Icon button", 0f, 0f, 10f, 48f, row, fill = if (sel) M3.primary else M3.surfaceHigh, radius = if (sel) 14f else 24f, layout = hug(ph = if (sel) 20f else 12f, pv = 12f))
            icon(ic, 0f, 0f, f, if (sel) M3.onPrimary else M3.onSurfaceVariant)
        }
    },
    item("m3e-icon-button-sizes", LibCategory.EXPRESSIVE, "Icon button sizes", "Размеры кнопок-иконок", "Narrow · default · wide", "Узкая · обычная · широкая") {
        val row = frame("Icon buttons", 0f, 0f, 10f, 10f, layout = hug(gap = 12f, ph = 0f, pv = 0f))
        listOf(Triple(32f, 4f, 20f), Triple(40f, 8f, 24f), Triple(56f, 16f, 24f), Triple(96f, 32f, 32f)).forEach { (h, ph, ic) ->
            val f = frame("Icon button", 0f, 0f, 10f, h, row, fill = M3.secondaryContainer, radius = h / 2f, layout = hug(ph = ph + (h - ic) / 4f, pv = (h - ic) / 2f))
            icon(Icons.Outlined.FavoriteBorder, 0f, 0f, f, M3.onSecondaryContainer, ic)
        }
    },
    item("m3e-fab-menu", LibCategory.EXPRESSIVE, "FAB menu", "Меню FAB", "Opens from a FAB", "Раскрывается из FAB") {
        val col = frame("FAB menu", 0f, 0f, 10f, 10f, layout = hug(LayoutDirection.VERTICAL, gap = 4f, ph = 0f, pv = 0f).copy(align = LayoutAlign.END))
        listOf(Icons.Outlined.Edit to tr("Note", "Заметка"), Icons.Outlined.Person to tr("Contact", "Контакт"), Icons.Outlined.Star to tr("Favorite", "Избранное")).forEach { (ic, l) ->
            val f = frame("Menu item", 0f, 0f, 10f, 56f, col, fill = M3.primaryContainer, radius = 28f, layout = hug(gap = 12f, ph = 24f, pv = 16f))
            icon(ic, 0f, 0f, f, M3.onPrimaryContainer)
            text("Label", 0f, 0f, l, f, 16f, 500, M3.onPrimaryContainer)
        }
        val close = frame("Close FAB", 0f, 0f, 56f, 56f, col, fill = M3.primary, radius = 28f, layout = hug(ph = 16f, pv = 16f), effects = elevation(3))
        icon(Icons.Outlined.Close, 0f, 0f, close, M3.onPrimary)
    },
    item("m3e-extended-fab-sizes", LibCategory.EXPRESSIVE, "Extended FAB sizes", "Размеры расширенной FAB", "Small · medium · large", "Малая · средняя · большая") {
        val col = frame("Extended FABs", 0f, 0f, 10f, 10f, layout = hug(LayoutDirection.VERTICAL, gap = 12f, ph = 0f, pv = 0f).copy(align = LayoutAlign.START))
        listOf(Triple(56f, 16f, 16f), Triple(80f, 20f, 22f), Triple(96f, 28f, 24f)).forEach { (h, r, fs) ->
            val f = frame("Extended FAB", 0f, 0f, 10f, h, col, fill = M3.tertiaryContainer, radius = r, layout = hug(gap = 12f, ph = h * 0.3f, pv = (h - 24f) / 2f), effects = elevation(3))
            icon(Icons.Outlined.Edit, 0f, 0f, f, M3.onTertiaryContainer, if (h > 70f) 28f else 24f)
            text("Label", 0f, 0f, tr("Compose", "Написать"), f, fs, 500, M3.onTertiaryContainer)
        }
    },
    item("m3e-floating-toolbar", LibCategory.EXPRESSIVE, "Floating toolbar", "Плавающая панель", "Tools that hover over content", "Инструменты поверх контента") {
        val row = frame("Floating toolbar", 0f, 0f, 10f, 10f, layout = hug(gap = 8f, ph = 0f, pv = 0f))
        val bar = frame("Toolbar", 0f, 0f, 10f, 64f, row, fill = M3.surfaceContainer, radius = 32f, layout = hug(gap = 4f, ph = 8f, pv = 8f), effects = elevation(3))
        listOf(Icons.Outlined.Edit, Icons.Outlined.Mic, Icons.Outlined.Share, Icons.Outlined.MoreVert).forEachIndexed { i, ic ->
            val b = frame("Icon button", 0f, 0f, 48f, 48f, bar, fill = if (i == 0) M3.secondaryContainer else null, radius = 24f, layout = hug(ph = 12f, pv = 12f))
            icon(ic, 0f, 0f, b, if (i == 0) M3.onSecondaryContainer else M3.onSurfaceVariant)
        }
        val fab = frame("FAB", 0f, 0f, 64f, 64f, row, fill = M3.primaryContainer, radius = 16f, layout = hug(ph = 20f, pv = 20f), effects = elevation(3))
        icon(Icons.Outlined.Add, 0f, 0f, fab, M3.onPrimaryContainer)
    },
    item("m3e-floating-toolbar-vibrant", LibCategory.EXPRESSIVE, "Vibrant toolbar", "Яркая панель", "Floating, in primary colours", "Плавающая, основной цвет") {
        val bar = frame("Vibrant toolbar", 0f, 0f, 10f, 64f, fill = M3.primaryContainer, radius = 32f, layout = hug(gap = 4f, ph = 8f, pv = 8f), effects = elevation(3))
        listOf(Icons.Outlined.FormatBold, Icons.Outlined.FormatItalic, Icons.Outlined.FormatUnderlined, Icons.Outlined.Edit).forEachIndexed { i, ic ->
            val b = frame("Icon button", 0f, 0f, 48f, 48f, bar, fill = if (i == 1) M3.primary else null, radius = 24f, layout = hug(ph = 12f, pv = 12f))
            icon(ic, 0f, 0f, b, if (i == 1) M3.onPrimary else M3.onPrimaryContainer)
        }
    },
    item("m3e-docked-toolbar", LibCategory.EXPRESSIVE, "Docked toolbar", "Закреплённая панель", "Full width at the bottom", "Во всю ширину снизу") {
        // Docked toolbar (M3 Expressive): 64 dp, surface container, actions spread evenly with 16 dp side padding
        val f = frame("Docked toolbar", 0f, 0f, 412f, 64f, fill = M3.surfaceContainer, layout = fixedLay(ph = 16f).copy(spaceBetween = true))
        listOf(Icons.Outlined.Home, Icons.Outlined.Search, Icons.Outlined.Add, Icons.Outlined.Notifications, Icons.Outlined.Person).forEachIndexed { i, ic ->
            if (i == 2) {
                val b = frame("FAB", 0f, 0f, 56f, 56f, f, fill = M3.primaryContainer, radius = 16f, layout = fixedLay())
                icon(ic, 0f, 0f, b, M3.onPrimaryContainer)
            } else iconButton(ic, f)
        }
    },
    item("m3e-navbar", LibCategory.EXPRESSIVE, "Flexible navigation bar", "Гибкая панель навигации", "Short bar, label beside icon", "Короткая, подпись рядом") {
        // Flexible navigation bar (horizontal items): 64 dp; each slot fills an equal share, the item is a 40 dp pill
        // (16 dp padding, 4 dp between icon and Label medium)
        val f = frame("Navigation bar", 0f, 0f, 600f, 64f, fill = M3.surfaceContainer, layout = fixedLay(ph = 8f))
        val items = listOf(Icons.Outlined.Home to tr("Home", "Главная"), Icons.Outlined.Search to tr("Search", "Поиск"), Icons.Outlined.Star to tr("Saved", "Избранное"), Icons.Outlined.Person to tr("Profile", "Профиль"))
        items.forEachIndexed { i, (ic, l) ->
            val sel = i == 0
            val slot = frame("Destination", 0f, 0f, 146f, 64f, f, layout = fixedLay()); fill(slot, w = true, h = true)
            val pill = frame("Item", 0f, 0f, 10f, 40f, slot, fill = if (sel) M3.secondaryContainer else null, radius = 20f, layout = hug(gap = 4f, ph = 16f, pv = 8f))
            icon(ic, 0f, 0f, pill, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant)
            text("Label", 0f, 0f, l, pill, 12f, 500, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant)
        }
    },
    item("m3e-rail-expanded", LibCategory.EXPRESSIVE, "Expanded navigation rail", "Раскрытая боковая навигация", "Replaces the drawer", "Вместо выдвижного меню") {
        // Expanded navigation rail (M3 Expressive): 220 dp, 20 dp side padding; menu button, extended FAB, then 56 dp items
        val f = frame("Navigation rail", 0f, 0f, 220f, 360f, fill = M3.surface, layout = fixedLay(LayoutDirection.VERTICAL, gap = 4f, ph = 20f, pv = 16f, align = LayoutAlign.START).copy(justify = LayoutAlign.START))
        iconButton(Icons.Outlined.Menu, f)
        val fab = frame("Extended FAB", 0f, 0f, 10f, 56f, f, fill = M3.primaryContainer, radius = 16f, layout = hug(gap = 8f, ph = 16f, pv = 16f))
        icon(Icons.Outlined.Edit, 0f, 0f, fab, M3.onPrimaryContainer)
        text("Label", 0f, 0f, tr("Compose", "Написать"), fab, 16f, 500, M3.onPrimaryContainer)
        spacerFixed(f, 12f)
        listOf(Icons.Outlined.Home to tr("Home", "Главная"), Icons.Outlined.Star to tr("Saved", "Избранное"), Icons.Outlined.Settings to tr("Settings", "Настройки")).forEachIndexed { i, (ic, l) ->
            val sel = i == 0
            val row = frame("Item", 0f, 0f, 180f, 56f, f, fill = if (sel) M3.secondaryContainer else null, radius = 28f, layout = fixedLay(gap = 12f, ph = 16f)); fill(row)
            icon(ic, 0f, 0f, row, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant)
            fill(text("Label", 0f, 0f, l, row, 14f, 500, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant, width = 120f))
        }
    },
    item("m3e-loading", LibCategory.EXPRESSIVE, "Loading indicator", "Индикатор загрузки", "Morphing shape in a container", "Меняющаяся фигура в контейнере") {
        val row = frame("Loading indicators", 0f, 0f, 10f, 10f, layout = hug(gap = 16f, ph = 0f, pv = 0f))
        val c = frame("Contained", 0f, 0f, 48f, 48f, row, fill = M3.primaryContainer, radius = 24f, layout = hug(ph = 8f, pv = 8f))
        node(Node(newId(), NodeType.STAR, "Shape", null, 0f, 0f, 32f, 32f, sides = 10, innerRatio = 0.72f, cornerRadius = 2f, innerCorner = 1.5f, fills = listOf(Fill(M3.onPrimaryContainer))), 0f, 0f, c)
        node(Node(newId(), NodeType.STAR, "Shape", null, 0f, 0f, 38f, 38f, sides = 8, innerRatio = 0.74f, cornerRadius = 5f, innerCorner = 4f, fills = listOf(Fill(M3.primary))), 0f, 0f, row)
    },
    item("m3e-wavy-linear", LibCategory.EXPRESSIVE, "Wavy progress", "Волнистый прогресс", "Linear, with a wave", "Линейный, волной") {
        val f = frame("Wavy progress", 0f, 0f, 280f, 12f)
        val wave = Path()
        val len = 170f
        wave.moveTo(2f, 6f)
        var x = 2f
        while (x < len) {
            wave.quadraticTo(x + 5f, 1f, x + 10f, 6f)
            wave.quadraticTo(x + 15f, 11f, x + 20f, 6f)
            x += 20f
        }
        path("Active", 0f, 0f, f, wave, stroke = StrokeStyle(M3.primary, 4f, round = true))
        rect("Track", len + 8f, 4f, 280f - len - 14f, 4f, f, M3.secondaryContainer, 2f)
        dot("Stop", 274f, 4f, 4f, f, M3.primary)
    },
    item("m3e-wavy-circular", LibCategory.EXPRESSIVE, "Wavy circular progress", "Волнистый круговой", "Circular, with a wave", "Круговой, волной") {
        val f = frame("Wavy circular progress", 0f, 0f, 48f, 48f)
        val p = Path()
        val c = 24f
        val steps = 180
        for (k in 0..steps) {
            val t = k / steps.toFloat()
            val a = -kotlin.math.PI / 2 + t * 2 * kotlin.math.PI * 0.72
            val r = 19f + 1.6f * kotlin.math.sin(t * 2 * kotlin.math.PI * 7.2).toFloat()
            val px = c + r * kotlin.math.cos(a).toFloat()
            val py = c + r * kotlin.math.sin(a).toFloat()
            if (k == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        path("Active", 0f, 0f, f, p, stroke = StrokeStyle(M3.primary, 4f, round = true))
        val arc = nodes.size
        ring("Track", 5f, 5f, 38f, f, StrokeStyle(M3.secondaryContainer, 4f, dash = 26f, gap = 200f, round = true))
        nodes[arc] = nodes[arc].copy(rotation = 172f)
    },
    item("m3e-wavy-slider", LibCategory.EXPRESSIVE, "Wavy slider", "Волнистый слайдер", "Expressive active track", "Выразительный активный трек") {
        val f = frame("Wavy slider", 0f, 0f, 280f, 44f)
        val wave = Path()
        wave.moveTo(4f, 22f)
        var x = 4f
        while (x < 128f) {
            wave.quadraticTo(x + 6f, 14f, x + 12f, 22f)
            wave.quadraticTo(x + 18f, 30f, x + 24f, 22f)
            x += 24f
        }
        path("Active track", 0f, 0f, f, wave, stroke = StrokeStyle(M3.primary, 6f, round = true))
        rect("Handle", 140f, 2f, 4f, 40f, f, M3.primary, 2f)
        rect("Inactive track", 152f, 14f, 128f, 16f, f, M3.secondaryContainer, 8f)
        dot("Stop", 268f, 20f, 4f, f, M3.primary)
    },
    item("m3e-slider-inset", LibCategory.EXPRESSIVE, "Slider with icon", "Слайдер с иконкой", "Large track, inset icon", "Крупный трек, иконка внутри") {
        val f = frame("Slider", 0f, 0f, 300f, 56f)
        rect("Active track", 0f, 0f, 170f, 56f, f, M3.primary, 16f)
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(16f, 4f, 4f, 16f))
        icon(Icons.Outlined.Notifications, 16f, 16f, f, M3.onPrimary)
        rect("Handle", 176f, 0f, 4f, 56f, f, M3.primary, 2f)
        rect("Inactive track", 186f, 0f, 114f, 56f, f, M3.secondaryContainer, 16f)
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(4f, 16f, 16f, 4f))
    },
    item("m3e-carousel", LibCategory.EXPRESSIVE, "Carousel", "Карусель", "Multi-browse layout", "Несколько карточек") {
        val row = frame("Carousel", 0f, 0f, 10f, 10f, layout = hug(gap = 8f, ph = 16f, pv = 8f))
        listOf(186f to 0xFFD0BCFF, 120f to 0xFFFFD8E4, 56f to 0xFFCCE8E7).forEach { (w, c) ->
            val card = frame("Item", 0f, 0f, w, 200f, row, fill = c, radius = 28f, clip = true)
            if (w > 150f) text("Label", 16f, 164f, tr("Mountains", "Горы"), card, 16f, 500, M3.onSurface)
        }
    },
    item("m3e-segmented-list", LibCategory.EXPRESSIVE, "Segmented list", "Сегментированный список", "Grouped rows with gaps", "Группа строк с зазорами") {
        val col = frame("Segmented list", 0f, 0f, 360f, 10f, layout = AutoLayout(LayoutDirection.VERTICAL, 2f, 0f, 0f, LayoutAlign.START, true))
        val rows = listOf(Icons.Outlined.Notifications to tr("Notifications", "Уведомления"), Icons.Outlined.Lock to tr("Privacy", "Конфиденциальность"), Icons.Outlined.Info to tr("About", "О приложении"))
        rows.forEachIndexed { i, (ic, l) ->
            val r = frame(l, 0f, 0f, 360f, 72f, col, fill = M3.surfaceContainer)
            nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(if (i == 0) 24f else 6f, if (i == 0) 24f else 6f, if (i == rows.lastIndex) 24f else 6f, if (i == rows.lastIndex) 24f else 6f))
            val circle = frame("Icon", 16f, 16f, 40f, 40f, r, fill = M3.secondaryContainer, radius = 20f, layout = hug(ph = 8f, pv = 8f))
            icon(ic, 0f, 0f, circle, M3.onSecondaryContainer)
            text("Title", 72f, 24f, l, r, 16f, 500, M3.onSurface)
            icon(Icons.Outlined.KeyboardArrowDown, 320f, 24f, r, M3.onSurfaceVariant)
        }
    },
    item("m3e-search-app-bar", LibCategory.EXPRESSIVE, "Search app bar", "Панель с поиском", "Search front and centre", "Поиск в центре") {
        // Search app bar (M3 Expressive): 64 dp; the 56 dp search field (full radius, surface container high) fills the middle
        val f = frame("Search app bar", 0f, 0f, 412f, 72f, fill = M3.surface, layout = fixedLay(gap = 4f, ph = 4f))
        iconButton(Icons.Outlined.Menu, f, M3.onSurface)
        val bar = frame("Search", 0f, 0f, 300f, 56f, f, fill = M3.surfaceHigh, radius = 28f, layout = fixedLay(gap = 12f, ph = 16f)); fill(bar)
        icon(Icons.Outlined.Search, 0f, 0f, bar, M3.onSurfaceVariant)
        fill(text("Hint", 0f, 0f, tr("Search", "Поиск"), bar, 16f, 400, M3.onSurfaceVariant, width = 200f))
        val av = frame("Avatar", 0f, 0f, 48f, 48f, f, layout = fixedLay())
        dot("Avatar", 0f, 0f, 32f, av, M3.tertiaryContainer)
    },
    // ---------------------------------------------------------------- Pickers & menus
    item("menu", LibCategory.PICKERS, "Menu", "Меню", "List of actions", "Список действий") {
        val f = frame("Menu", 0f, 0f, 200f, 10f, fill = M3.surfaceContainer, radius = 16f, effects = elevation(2), layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 0f, 8f, LayoutAlign.START, true))
        listOf(Icons.Outlined.Edit to tr("Edit", "Изменить"), Icons.Outlined.Share to tr("Share", "Поделиться"), Icons.Outlined.Close to tr("Remove", "Убрать")).forEachIndexed { i, (ic, l) ->
            val r = frame("Item", 0f, 0f, 200f, 48f, f, fill = if (i == 0) M3.secondaryContainer else null)
            icon(ic, 12f, 12f, r, if (i == 0) M3.onSecondaryContainer else M3.onSurfaceVariant)
            text("Label", 48f, 14f, l, r, 14f, 500, if (i == 0) M3.onSecondaryContainer else M3.onSurface)
        }
    },
    item("date-picker", LibCategory.PICKERS, "Date picker", "Выбор даты", "Month grid", "Сетка месяца") {
        // Modal date picker (material3 tokens): 360 dp wide, surface container high, 28 dp corners; 120 dp header —
        // supporting text Label large, headline Headline large; weekdays and dates Body large in 48 dp cells, 40 dp circles
        val f = frame("Date picker", 0f, 0f, 360f, 456f, fill = M3.surfaceHigh, radius = 28f, effects = elevation(3))
        text("Label", 24f, 16f, tr("Select date", "Выберите дату"), f, 14f, 500, M3.onSurfaceVariant)
        text("Headline", 24f, 60f, tr("Mon, Aug 17", "Пн, 17 авг."), f, 32f, 400, M3.onSurfaceVariant)
        rect("Divider", 0f, 120f, 360f, 1f, f, M3.outlineVariant)
        text("Month", 24f, 136f, tr("August 2026", "Август 2026"), f, 14f, 500, M3.onSurfaceVariant)
        val days = if (app.maket.ui.I18n.language == app.maket.ui.AppLanguage.RU) listOf("П", "В", "С", "Ч", "П", "С", "В") else listOf("S", "M", "T", "W", "T", "F", "S")
        days.forEachIndexed { i, d -> text("Day", 12f + i * 48f, 172f, d, f, 16f, 400, M3.onSurface, width = 48f, align = TextAlignment.CENTER) }
        for (k in 0 until 31) {
            val col = (k + 5) % 7
            val row = (k + 5) / 7
            val x = 16f + col * 48f
            val y = 208f + row * 48f
            if (k == 16) dot("Selected", x, y, 40f, f, M3.primary)
            if (k == 3) ring("Today", x, y, 40f, f, StrokeStyle(M3.primary, 1f, align = 1))
            text("Date", x, y + 9f, "${k + 1}", f, 16f, 400, if (k == 16) M3.onPrimary else if (k == 3) M3.primary else M3.onSurface, width = 40f, align = TextAlignment.CENTER)
        }
    },
    item("time-picker", LibCategory.PICKERS, "Time picker", "Выбор времени", "Dial", "Циферблат") {
        // Time picker (material3 tokens): surface container high, 28 dp corners; headline Label medium; time selectors
        // 96 × 80 (corner small, Display large 57), the dial 256 dp with a 48 dp selector, 2 dp track, 8 dp centre
        val f = frame("Time picker", 0f, 0f, 328f, 440f, fill = M3.surfaceHigh, radius = 28f, effects = elevation(3))
        text("Label", 24f, 24f, tr("Select time", "Выберите время"), f, 12f, 500, M3.onSurfaceVariant)
        val h = frame("Hours", 24f, 56f, 96f, 80f, f, fill = M3.primaryContainer, radius = 8f)
        text("Value", 0f, 8f, "07", h, 57f, 400, M3.onPrimaryContainer, width = 96f, align = TextAlignment.CENTER)
        text("Colon", 120f, 64f, ":", f, 57f, 400, M3.onSurface, width = 24f, align = TextAlignment.CENTER)
        val m = frame("Minutes", 144f, 56f, 96f, 80f, f, fill = M3.surfaceHighest, radius = 8f)
        text("Value", 0f, 8f, "30", m, 57f, 400, M3.onSurface, width = 96f, align = TextAlignment.CENTER)
        val dial = frame("Dial", 36f, 160f, 256f, 256f, f, fill = M3.surfaceHighest, radius = 128f)
        for (k in 1..12) {
            val a = -kotlin.math.PI / 2 + k * kotlin.math.PI / 6
            val cx = 128f + 100f * kotlin.math.cos(a).toFloat()
            val cy = 128f + 100f * kotlin.math.sin(a).toFloat()
            if (k == 7) dot("Selector", cx - 24f, cy - 24f, 48f, dial, M3.primary)
            text("Hour", cx - 20f, cy - 11f, "$k", dial, 16f, 400, if (k == 7) M3.onPrimary else M3.onSurface, width = 40f, align = TextAlignment.CENTER)
        }
        dot("Centre", 124f, 124f, 8f, dial, M3.primary)
        val hand = Path().apply { moveTo(128f, 128f); lineTo(128f + 76f * kotlin.math.cos(-kotlin.math.PI / 2 + 7 * kotlin.math.PI / 6).toFloat(), 128f + 76f * kotlin.math.sin(-kotlin.math.PI / 2 + 7 * kotlin.math.PI / 6).toFloat()) }
        path("Hand", 0f, 0f, dial, hand, stroke = StrokeStyle(M3.primary, 2f))
    },
    item("drawer", LibCategory.PICKERS, "Navigation drawer", "Навигационное меню", "Side panel with destinations", "Боковая панель разделов") {
        // Modal navigation drawer: 360 dp max, surface container low, 16 dp trailing corners; 12 dp padding,
        // 56 dp items (full radius), 24 dp icon, Label large 14, active item secondary container
        val f = frame("Navigation drawer", 0f, 0f, 300f, 360f, fill = M3.surfaceLow, effects = elevation(1), layout = fixedLay(LayoutDirection.VERTICAL, ph = 12f, pv = 12f, align = LayoutAlign.START).copy(justify = LayoutAlign.START))
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(0f, 16f, 16f, 0f))
        val h = frame("Header", 0f, 0f, 276f, 56f, f, layout = fixedLay(ph = 16f, align = LayoutAlign.CENTER).copy(direction = LayoutDirection.HORIZONTAL)); fill(h)
        fill(text("Title", 0f, 0f, "Noderaft", h, 14f, 500, M3.onSurfaceVariant, width = 240f))
        listOf(Icons.Outlined.Home to tr("Home", "Главная"), Icons.Outlined.Star to tr("Starred", "Избранное"), Icons.Outlined.Notifications to tr("Updates", "Обновления"), Icons.Outlined.Settings to tr("Settings", "Настройки")).forEachIndexed { i, (ic, l) ->
            val sel = i == 0
            val r = frame("Item", 0f, 0f, 276f, 56f, f, fill = if (sel) M3.secondaryContainer else null, radius = 28f, layout = fixedLay(gap = 12f, ph = 16f).copy(paddingH = 16f)); fill(r)
            icon(ic, 0f, 0f, r, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant)
            fill(text("Label", 0f, 0f, l, r, 14f, if (sel) 600 else 500, if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant, width = 200f))
        }
    },
    item("side-sheet", LibCategory.PICKERS, "Side sheet", "Боковой лист", "Extra content at the side", "Доп. содержимое сбоку") {
        // Modal side sheet: surface container low, 16 dp leading corners; header 24 dp padding (Title large) with a close button,
        // content rows, actions at the bottom
        val f = frame("Side sheet", 0f, 0f, 320f, 360f, fill = M3.surfaceLow, effects = elevation(1), layout = fixedLay(LayoutDirection.VERTICAL, gap = 0f, align = LayoutAlign.START).copy(justify = LayoutAlign.START))
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(16f, 0f, 0f, 16f))
        val head = frame("Header", 0f, 0f, 320f, 72f, f, layout = fixedLay(gap = 8f, ph = 12f).copy(paddingH = 12f)); fill(head)
        nodes[nodes.lastIndex] = nodes.last().copy(layout = nodes.last().layout!!.copy(paddingH = 0f))
        spacerFixed(head, 24f)
        fill(text("Title", 0f, 0f, tr("Filters", "Фильтры"), head, 22f, 400, M3.onSurfaceVariant, width = 200f))
        iconButton(Icons.Outlined.Close, head)
        spacerFixed(head, 12f)
        listOf(tr("Price", "Цена"), tr("Rating", "Рейтинг"), tr("Distance", "Расстояние")).forEachIndexed { i, l ->
            val on = i == 0
            val row = frame("Row", 0f, 0f, 320f, 56f, f, layout = fixedLay(gap = 16f, ph = 24f)); fill(row)
            fill(text("Option", 0f, 0f, l, row, 16f, 400, M3.onSurface, width = 200f))
            val sw = frame("Switch", 0f, 0f, 52f, 32f, row, fill = if (on) M3.primary else M3.surfaceHighest, radius = 16f, stroke = if (on) null else StrokeStyle(M3.outline, 2f, align = 1))
            dot("Handle", if (on) 24f else 8f, if (on) 4f else 8f, if (on) 24f else 16f, sw, if (on) M3.onPrimary else M3.outline)
        }
        fill(spacer(f), w = true, h = true)
        val a = frame("Actions", 0f, 0f, 320f, 88f, f, layout = fixedLay(gap = 8f, ph = 24f, align = LayoutAlign.CENTER)); fill(a)
        filledButton(tr("Apply", "Применить"), a)
    },
    item("tf-error", LibCategory.INPUTS, "Text field with error", "Поле с ошибкой", "Supporting text in red", "Подсказка красным") {
        // Outlined field in error: 2 dp error outline, trailing error icon (24 dp), supporting text 4 dp below (Body small)
        val col = frame("Text field · error", 0f, 0f, 280f, 84f, clip = false, layout = fixedW(gap = 4f))
        val f = frame("Field", 0f, 0f, 280f, 56f, col, radius = 4f, stroke = StrokeStyle(M3.error, 2f, align = 1), clip = false,
            layout = AutoLayout(LayoutDirection.HORIZONTAL, 12f, 16f, 0f, LayoutAlign.CENTER, hug = false).copy(paddingH = 16f)); fill(f)
        nodes[nodes.lastIndex] = nodes.last().copy(fillW = true)
        fill(text("Value", 0f, 0f, "••••••", f, 16f, 400, M3.onSurface, width = 200f))
        icon(Icons.Outlined.Info, 0f, 0f, f, M3.error)
        absolute(rect("Label background", 12f, -8f, 68f, 16f, f, M3.surface))
        absolute(text("Label", 16f, -9f, tr("Password", "Пароль"), f, 12f, 400, M3.error))
        val sup = frame("Supporting", 0f, 0f, 280f, 16f, col, layout = fixedW(ph = 16f)); fill(sup)
        fill(text("Supporting", 0f, 0f, tr("At least 8 characters", "Минимум 8 символов"), sup, 12f, 400, M3.error, width = 248f))
    },
)


// ================================================================== configurable components

sealed class LibProp(val key: String, val title: () -> String)
class ChoiceProp(key: String, title: () -> String, val options: List<Pair<String, () -> String>>) : LibProp(key, title)
class ToggleProp(key: String, title: () -> String) : LibProp(key, title)
class NumberProp(key: String, title: () -> String, val min: Float, val max: Float, val suffix: String = "") : LibProp(key, title)
class TextProp(key: String, title: () -> String) : LibProp(key, title)
class IconProp(key: String, title: () -> String) : LibProp(key, title)

/** A component whose look is set by properties; changing one rebuilds its layers in place. */
class ParamComponent internal constructor(
    val id: String,
    val title: () -> String,
    val props: List<LibProp>,
    val defaults: Map<String, String>,
    val visibleIf: (LibProp, Map<String, String>) -> Boolean = { _, _ -> true },
    internal val builder: B.(Map<String, String>) -> Unit,
) {
    fun build(o: Offset, values: Map<String, String>): List<Node> = B(o).apply { builder(defaults + values) }.nodes
}

private fun Map<String, String>.on(k: String) = this[k] == "true"
private fun Map<String, String>.num(k: String, d: Float) = this[k]?.toFloatOrNull() ?: d
private fun iconByName(name: String?, fallback: ImageVector): ImageVector =
    iconByName(name) ?: fallback

private val sizes = listOf("xs" to { "XS" }, "s" to { "S" }, "m" to { "M" }, "l" to { "L" }, "xl" to { "XL" })
private val shapeOpts = listOf("round" to { tr("Round", "Круглая") }, "square" to { tr("Square", "Квадратная") })
private val sizeIndex = mapOf("xs" to 0, "s" to 1, "m" to 2, "l" to 3, "xl" to 4)

private fun t(en: String, ru: String): () -> String = { tr(en, ru) }

/** Fill and content colours for a button style; [selected] applies the toggle colours. */
private fun buttonColors(style: String?, toggle: Boolean, selected: Boolean): Triple<Long?, Long, StrokeStyle?> = when (style) {
    "tonal" -> if (toggle && selected) Triple(M3.primary, M3.onPrimary, null) else Triple(M3.secondaryContainer, M3.onSecondaryContainer, null)
    "outlined" -> if (toggle && selected) Triple(M3.inverseSurface, M3.inverseOnSurface, null) else Triple(null, M3.onSurfaceVariant, StrokeStyle(M3.outlineVariant, 1f, align = 1))
    "elevated" -> if (toggle && selected) Triple(M3.primary, M3.onPrimary, null) else Triple(M3.surfaceLow, M3.primary, null)
    "text" -> Triple(null, M3.primary, null)
    else -> if (toggle && !selected) Triple(M3.surfaceContainer, M3.onSurfaceVariant, null) else Triple(M3.primary, M3.onPrimary, null)
}

val ParamButton = ParamComponent(
    "p-button", t("Button", "Кнопка"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("filled" to t("Filled", "Заливная"), "tonal" to t("Tonal", "Тональная"), "outlined" to t("Outlined", "Контурная"), "elevated" to t("Elevated", "Приподнятая"), "text" to t("Text", "Текст"))),
        ChoiceProp("size", t("Size", "Размер"), sizes),
        ChoiceProp("shape", t("Shape", "Форма"), shapeOpts),
        TextProp("label", t("Label", "Подпись")),
        ToggleProp("showIcon", t("Leading icon", "Иконка")),
        IconProp("icon", t("Icon", "Иконка")),
        ToggleProp("toggle", t("Toggle button", "Кнопка-переключатель")),
        ToggleProp("selected", t("Selected", "Выбрана")),
    ),
    mapOf("style" to "filled", "size" to "s", "shape" to "round", "label" to "Button", "showIcon" to "false", "icon" to "Edit", "toggle" to "false", "selected" to "false"),
    visibleIf = { p, v -> when (p.key) { "icon" -> v.on("showIcon"); "selected" -> v.on("toggle"); else -> true } },
) { v ->
    val i = sizeIndex[v["size"]] ?: 1
    val h = listOf(32f, 40f, 56f, 96f, 136f)[i]
    val ph = listOf(12f, 16f, 24f, 48f, 64f)[i]
    val fs = listOf(14f, 14f, 16f, 24f, 32f)[i]
    val ic = listOf(20f, 20f, 24f, 32f, 40f)[i]
    val gap = listOf(4f, 8f, 8f, 12f, 16f)[i]
    val square = listOf(12f, 12f, 16f, 28f, 28f)[i]
    val toggle = v.on("toggle")
    val sel = toggle && v.on("selected")
    // Toggle buttons morph: round ↔ square when selected
    val isSquare = (v["shape"] == "square") != sel
    val (bg, fg, stroke) = buttonColors(v["style"], toggle, sel)
    val label = v["label"].orEmpty().ifBlank { "Button" }
    val f = frame(tr("Button", "Кнопка"), 0f, 0f, 10f, h, fill = bg, radius = if (isSquare) square else h / 2f, stroke = stroke,
        layout = hug(gap = gap, ph = if (v.on("showIcon")) ph - 4f else ph, pv = (h - fs * 1.2f) / 2f), effects = if (v["style"] == "elevated" && !sel) elevation(1) else emptyList())
    if (v.on("showIcon")) icon(iconByName(v["icon"], Icons.Outlined.Edit), 0f, 0f, f, fg, ic)
    text("Label", 0f, 0f, label, f, fs, 500, fg)
}

val ParamIconButton = ParamComponent(
    "p-icon-button", t("Icon button", "Кнопка-иконка"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("standard" to t("Standard", "Обычная"), "filled" to t("Filled", "Заливная"), "tonal" to t("Tonal", "Тональная"), "outlined" to t("Outlined", "Контурная"))),
        ChoiceProp("size", t("Size", "Размер"), sizes),
        ChoiceProp("width", t("Width", "Ширина"), listOf("narrow" to t("Narrow", "Узкая"), "default" to t("Default", "Обычная"), "wide" to t("Wide", "Широкая"))),
        ChoiceProp("shape", t("Shape", "Форма"), shapeOpts),
        IconProp("icon", t("Icon", "Иконка")),
        ToggleProp("toggle", t("Toggle", "Переключатель")),
        ToggleProp("selected", t("Selected", "Выбрана")),
    ),
    mapOf("style" to "tonal", "size" to "s", "width" to "default", "shape" to "round", "icon" to "Favorite", "toggle" to "false", "selected" to "false"),
    visibleIf = { p, v -> p.key != "selected" || v.on("toggle") },
) { v ->
    val i = sizeIndex[v["size"]] ?: 1
    val h = listOf(32f, 40f, 56f, 96f, 136f)[i]
    val w = when (v["width"]) {
        "narrow" -> listOf(28f, 32f, 48f, 64f, 104f)[i]
        "wide" -> listOf(40f, 52f, 72f, 128f, 184f)[i]
        else -> h
    }
    val ic = listOf(20f, 24f, 24f, 32f, 40f)[i]
    val sel = v.on("toggle") && v.on("selected")
    val square = listOf(10f, 12f, 16f, 28f, 28f)[i]
    val isSquare = (v["shape"] == "square") != sel
    val (bg, fg, stroke) = when (v["style"]) {
        "filled" -> if (v.on("toggle") && !sel) Triple(M3.surfaceContainer, M3.primary, null) else Triple(M3.primary, M3.onPrimary, null)
        "tonal" -> if (sel) Triple(M3.secondaryContainer, M3.onSecondaryContainer, null) else Triple(if (v.on("toggle")) M3.surfaceContainer else M3.secondaryContainer, if (v.on("toggle")) M3.onSurfaceVariant else M3.onSecondaryContainer, null)
        "outlined" -> if (sel) Triple(M3.inverseSurface, M3.inverseOnSurface, null) else Triple(null, M3.onSurfaceVariant, StrokeStyle(M3.outlineVariant, 1f, align = 1))
        else -> Triple(null, if (sel) M3.primary else M3.onSurfaceVariant, null)
    }
    val f = frame(tr("Icon button", "Кнопка-иконка"), 0f, 0f, w, h, fill = bg, radius = if (isSquare) square else h / 2f, stroke = stroke)
    icon(iconByName(v["icon"], Icons.Outlined.FavoriteBorder), (w - ic) / 2f, (h - ic) / 2f, f, fg, ic)
}

private val containerColors = listOf(
    "primary" to t("Primary", "Основной"), "secondary" to t("Secondary", "Вторичный"),
    "tertiary" to t("Tertiary", "Третичный"), "surface" to t("Surface", "Поверхность"),
)
private fun containerPair(c: String?): Pair<Long, Long> = when (c) {
    "secondary" -> M3.secondaryContainer to M3.onSecondaryContainer
    "tertiary" -> M3.tertiaryContainer to M3.onTertiaryContainer
    "surface" -> M3.surfaceHigh to M3.primary
    "vibrant" -> M3.primary to M3.onPrimary
    else -> M3.primaryContainer to M3.onPrimaryContainer
}

val ParamFab = ParamComponent(
    "p-fab", t("FAB", "FAB"),
    listOf(
        ChoiceProp("size", t("Size", "Размер"), listOf("s" to t("Small", "Малая"), "m" to t("Regular", "Обычная"), "l" to t("Medium", "Средняя"), "xl" to t("Large", "Большая"))),
        ChoiceProp("color", t("Colour", "Цвет"), containerColors + ("vibrant" to t("Vibrant", "Яркий"))),
        ToggleProp("extended", t("Extended (with label)", "Расширенная (с подписью)")),
        TextProp("label", t("Label", "Подпись")),
        IconProp("icon", t("Icon", "Иконка")),
    ),
    mapOf("size" to "m", "color" to "primary", "extended" to "false", "label" to "Compose", "icon" to "Add"),
    visibleIf = { p, v -> p.key != "label" || v.on("extended") },
) { v ->
    val (h, r, ic) = when (v["size"]) { "s" -> Triple(40f, 12f, 24f); "l" -> Triple(80f, 20f, 28f); "xl" -> Triple(96f, 28f, 36f); else -> Triple(56f, 16f, 24f) }
    val (bg, fg) = containerPair(v["color"])
    val ext = v.on("extended")
    val fs = when (v["size"]) { "l" -> 22f; "xl" -> 24f; else -> 16f }
    val f = frame("FAB", 0f, 0f, h, h, fill = bg, radius = r, layout = hug(gap = 12f, ph = if (ext) h * 0.3f else (h - ic) / 2f, pv = (h - ic) / 2f), effects = elevation(3))
    icon(iconByName(v["icon"], Icons.Outlined.Add), 0f, 0f, f, fg, ic)
    if (ext) text("Label", 0f, 0f, v["label"].orEmpty().ifBlank { "Compose" }, f, fs, 500, fg)
}

val ParamChip = ParamComponent(
    "p-chip", t("Chip", "Чип"),
    listOf(
        ChoiceProp("type", t("Type", "Тип"), listOf("assist" to t("Assist", "Подсказка"), "filter" to t("Filter", "Фильтр"), "input" to t("Input", "Ввод"), "suggestion" to t("Suggestion", "Предложение"))),
        TextProp("label", t("Label", "Подпись")),
        ToggleProp("selected", t("Selected", "Выбран")),
        ToggleProp("elevated", t("Elevated", "Приподнятый")),
        ToggleProp("showIcon", t("Leading icon", "Иконка")),
        IconProp("icon", t("Icon", "Иконка")),
    ),
    mapOf("type" to "assist", "label" to "Chip", "selected" to "false", "elevated" to "false", "showIcon" to "true", "icon" to "Share"),
    visibleIf = { p, v -> when (p.key) { "selected" -> v["type"] == "filter" || v["type"] == "input"; "icon" -> v.on("showIcon"); else -> true } },
) { v ->
    val sel = v.on("selected") && (v["type"] == "filter" || v["type"] == "input")
    val elev = v.on("elevated")
    val bg = when { sel -> M3.secondaryContainer; elev -> M3.surfaceLow; else -> null }
    val stroke = if (sel || elev) null else StrokeStyle(M3.outlineVariant, 1f, align = 1)
    val fg = if (sel) M3.onSecondaryContainer else M3.onSurfaceVariant
    val leading = v["type"] == "filter" && sel || v.on("showIcon")
    val trailing = v["type"] == "input"
    val f = frame(tr("Chip", "Чип"), 0f, 0f, 10f, 32f, fill = bg, radius = 8f, stroke = stroke,
        layout = hug(gap = 8f, ph = if (leading) 8f else 16f, pv = 6f).let { if (trailing) it.copy(paddingH = 10f) else it },
        effects = if (elev) elevation(1) else emptyList())
    if (leading) icon(if (v["type"] == "filter" && sel) Icons.Outlined.Check else iconByName(v["icon"], Icons.Outlined.Share), 0f, 0f, f, if (sel) fg else M3.primary, 18f)
    text("Label", 0f, 0f, v["label"].orEmpty().ifBlank { "Chip" }, f, 14f, 500, if (sel) fg else M3.onSurface)
    if (trailing) icon(Icons.Outlined.Close, 0f, 0f, f, fg, 18f)
}

val ParamSwitch = ParamComponent(
    "p-switch", t("Switch", "Выключатель"),
    listOf(ToggleProp("checked", t("On", "Включён")), ToggleProp("icons", t("Icons in the handle", "Иконки в ручке")), ToggleProp("disabled", t("Disabled", "Недоступен"))),
    mapOf("checked" to "true", "icons" to "false", "disabled" to "false"),
) { v ->
    val on = v.on("checked")
    val f = frame(tr("Switch", "Выключатель"), 0f, 0f, 52f, 32f, fill = if (on) M3.primary else M3.surfaceHighest, radius = 16f, stroke = if (on) null else StrokeStyle(M3.outline, 2f, align = 1))
    val hd = if (on || v.on("icons")) 24f else 16f
    val hx = if (on) 52f - 4f - hd else if (v.on("icons")) 4f else 8f
    dot("Handle", hx, (32f - hd) / 2f, hd, f, if (on) M3.onPrimary else M3.outline)
    if (v.on("icons")) icon(if (on) Icons.Outlined.Check else Icons.Outlined.Close, hx + 4f, (32f - 16f) / 2f, f, if (on) M3.onPrimaryContainer else M3.surfaceHighest, 16f)
    if (v.on("disabled")) nodes[0] = nodes[0].copy(opacity = 0.38f)
}

val ParamCheckbox = ParamComponent(
    "p-checkbox", t("Checkbox", "Флажок"),
    listOf(ChoiceProp("state", t("State", "Состояние"), listOf("checked" to t("Checked", "Отмечен"), "indeterminate" to t("Mixed", "Частично"), "off" to t("Empty", "Пуст"))), ToggleProp("error", t("Error", "Ошибка")), TextProp("label", t("Label", "Подпись"))),
    mapOf("state" to "checked", "error" to "false", "label" to "Remember me"),
) { v ->
    val st = v["state"]
    val col = if (v.on("error")) M3.error else M3.primary
    val row = frame(tr("Checkbox", "Флажок"), 0f, 0f, 10f, 10f, layout = hug(gap = 12f, ph = 11f, pv = 11f))
    val box = frame("Box", 0f, 0f, 18f, 18f, row, fill = if (st == "off") null else col, radius = 2f, stroke = if (st == "off") StrokeStyle(if (v.on("error")) M3.error else M3.onSurfaceVariant, 2f, align = 1) else null)
    if (st == "checked") icon(Icons.Outlined.Check, 0f, 0f, box, M3.onPrimary, 18f)
    if (st == "indeterminate") rect("Dash", 4f, 8f, 10f, 2f, box, M3.onPrimary, 1f)
    if (v["label"].orEmpty().isNotBlank()) text("Label", 0f, 0f, v["label"].orEmpty(), row, 16f, 400, M3.onSurface)
}

/** Sine wave from x0 to x1 as points: [amp] is the half-height, [len] the wavelength. */
private fun wavePts(x0: Float, x1: Float, cy: Float, amp: Float, len: Float, phase: Float = 0f): List<Offset> {
    val n = ((x1 - x0) / 1.5f).toInt().coerceIn(2, 600)
    return (0..n).map { k ->
        val x = x0 + (x1 - x0) * k / n
        Offset(x, cy + amp * kotlin.math.sin((x - x0) / len * 2 * kotlin.math.PI - phase).toFloat())
    }
}

/** Points along a circle arc; angles in degrees, 0° = 12 o'clock, clockwise. */
private fun arcPts(c: Float, r: Float, fromDeg: Float, sweepDeg: Float, wave: Float = 0f, waves: Float = 0f, phase: Float = 0f): List<Offset> {
    val n = (kotlin.math.abs(sweepDeg) / 2f).toInt().coerceIn(2, 360)
    return (0..n).map { k ->
        val t = k / n.toFloat()
        val a = ((fromDeg + sweepDeg * t - 90f) * kotlin.math.PI / 180.0).toFloat()
        val rr = r + wave * kotlin.math.sin(t * waves * 2 * kotlin.math.PI - phase).toFloat()
        Offset(c + rr * kotlin.math.cos(a), c + rr * kotlin.math.sin(a))
    }
}


val ParamProgress = ParamComponent(
    "p-progress", t("Progress indicator", "Индикатор прогресса"),
    listOf(
        ChoiceProp("type", t("Type", "Тип"), listOf("linear" to t("Linear", "Линейный"), "circular" to t("Circular", "Круговой"))),
        ToggleProp("wavy", t("Wavy (M3 Expressive)", "Волной (M3 Expressive)")),
        NumberProp("value", t("Progress", "Прогресс"), 0f, 100f, "%"),
        ChoiceProp("thickness", t("Thickness", "Толщина"), listOf("4" to { "4" }, "8" to { "8" })),
        NumberProp("width", t("Length", "Длина"), 80f, 600f),
    ),
    mapOf("type" to "linear", "wavy" to "false", "value" to "60", "thickness" to "4", "width" to "240"),
    visibleIf = { p, v -> p.key != "width" || v["type"] == "linear" },
) { v ->
    val value = v.num("value", 60f).coerceIn(0f, 100f) / 100f
    val th = v.num("thickness", 4f)
    val wavy = v.on("wavy")
    // Where the wave is in its travel (Play mode moves it; the editor shows it at rest)
    val phase = v.num("_phase", 0f)
    // …and how far a circular one has turned (Play mode spins it)
    val turn = v.num("_rot", 0f)
    if (v["type"] == "circular") {
        // Container grows with the track, so thick indicators keep their proportions
        val amp = if (wavy) th * 0.3f + 0.8f else 0f
        val d = 40f + th * 2f + amp * 2f
        val f = frame(tr("Circular progress", "Круговой прогресс"), 0f, 0f, d, d)
        val c = d / 2f
        val r = d / 2f - th / 2f - amp
        // Gap between indicator and track: round caps take th/2 each, plus 4 px of air
        val gapDeg = ((th + 4f) / r * 180f / kotlin.math.PI.toFloat())
        val sweep = 360f * value
        when {
            value <= 0.001f -> node(Node(newId(), NodeType.ELLIPSE, "Track", null, 0f, 0f, r * 2f, r * 2f, strokes = listOf(StrokeStyle(M3.secondaryContainer, th))), c - r, c - r, f)
            value >= 0.999f -> poly("Indicator", arcPts(c, r, turn, 360f, amp, if (wavy) 12f else 0f, phase), f, StrokeStyle(M3.primary, th, round = true))
            else -> {
                val trackSweep = 360f - sweep - gapDeg * 2f
                if (trackSweep > 0.5f) poly("Track", arcPts(c, r, turn + sweep + gapDeg, trackSweep), f, StrokeStyle(M3.secondaryContainer, th, round = true))
                // Waves keep a constant length along the arc
                poly("Indicator", arcPts(c, r, turn, sweep, amp, if (wavy) 12f * value else 0f, phase), f, StrokeStyle(M3.primary, th, round = true))
            }
        }
    } else {
        val w = v.num("width", 240f)
        val h = if (wavy) th + 8f else th
        val f = frame(tr("Linear progress", "Линейный прогресс"), 0f, 0f, w, h)
        val ax = (w * value).coerceIn(0f, w)
        if (ax > 1f) {
            if (wavy) poly("Indicator", wavePts(th / 2f, ax - th / 2f, h / 2f, 2f, 20f, phase), f, StrokeStyle(M3.primary, th, round = true))
            else rect("Indicator", 0f, (h - th) / 2f, ax, th, f, M3.primary, th / 2f)
        }
        val tx = if (ax > 1f) ax + 4f else 0f
        if (w - tx > th) {
            rect("Track", tx, (h - th) / 2f, w - tx, th, f, M3.secondaryContainer, th / 2f)
            dot("Stop", w - th, (h - th) / 2f, th, f, M3.primary)
        }
    }
}

val ParamSlider = ParamComponent(
    "p-slider", t("Slider", "Слайдер"),
    listOf(
        NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"),
        ChoiceProp("size", t("Track size", "Размер трека"), sizes),
        ToggleProp("wavy", t("Wavy active track", "Волнистый трек")),
        ToggleProp("showIcon", t("Inset icon", "Иконка внутри")),
        IconProp("icon", t("Icon", "Иконка")),
        ToggleProp("stops", t("Stop indicators", "Точки шагов")),
        NumberProp("width", t("Length", "Длина"), 120f, 600f),
    ),
    mapOf("value" to "50", "size" to "xs", "wavy" to "false", "showIcon" to "false", "icon" to "Notifications", "stops" to "false", "width" to "280"),
    visibleIf = { p, v -> when (p.key) { "icon" -> v.on("showIcon"); "showIcon" -> (sizeIndex[v["size"]] ?: 0) >= 2; else -> true } },
) { v ->
    val i = sizeIndex[v["size"]] ?: 0
    val track = listOf(16f, 24f, 40f, 56f, 96f)[i]
    val handleH = listOf(44f, 44f, 52f, 68f, 108f)[i]
    val r = listOf(8f, 8f, 12f, 16f, 28f)[i]
    val w = v.num("width", 280f)
    val value = v.num("value", 50f).coerceIn(0f, 100f) / 100f
    val f = frame(tr("Slider", "Слайдер"), 0f, 0f, w, handleH)
    val hx = ((w - 4f) * value).coerceIn(0f, w - 4f)
    val cy = handleH / 2f
    if (hx > 6f) {
        if (v.on("wavy")) poly("Active track", wavePts(3f, hx - 6f, cy, 3f, 24f), f, StrokeStyle(M3.primary, 6f, round = true))
        else {
            rect("Active track", 0f, cy - track / 2f, hx - 6f, track, f, M3.primary, r)
            nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(r, 2f, 2f, r))
        }
    }
    if (v.on("showIcon") && i >= 2 && hx > track + 12f) {
        val ic = listOf(0f, 0f, 24f, 24f, 32f)[i]
        icon(iconByName(v["icon"], Icons.Outlined.Notifications), 12f, cy - ic / 2f, f, M3.onPrimary, ic)
    }
    rect("Handle", hx, 0f, 4f, handleH, f, M3.primary, 2f)
    if (w - hx - 10f > 4f) {
        rect("Inactive track", hx + 10f, cy - track / 2f, w - hx - 10f, track, f, M3.secondaryContainer, r)
        nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(2f, r, r, 2f))
    }
    if (v.on("stops")) {
        for (k in 0..10) {
            val sx = (w - 4f) * k / 10f
            if (kotlin.math.abs(sx - hx) < 8f) continue
            dot("Stop", sx.coerceIn(2f, w - 6f), cy - 2f, 4f, f, if (sx < hx) M3.onPrimary else M3.primary)
        }
    } else if (w - hx - 10f > 12f) dot("Stop", w - 8f, cy - 2f, 4f, f, M3.primary)
}

val ParamToolbar = ParamComponent(
    "p-toolbar", t("Toolbar", "Панель инструментов"),
    listOf(
        ChoiceProp("color", t("Colour", "Цвет"), listOf("standard" to t("Standard", "Обычная"), "vibrant" to t("Vibrant", "Яркая"))),
        ChoiceProp("type", t("Type", "Тип"), listOf("floating" to t("Floating", "Плавающая"), "docked" to t("Docked", "Закреплённая"))),
        ChoiceProp("orientation", t("Orientation", "Ориентация"), listOf("h" to t("Horizontal", "Горизонтальная"), "v" to t("Vertical", "Вертикальная"))),
        NumberProp("count", t("Buttons", "Кнопок"), 2f, 6f),
        NumberProp("selected", t("Selected button", "Выбранная кнопка"), 0f, 6f),
        ToggleProp("fab", t("With FAB", "С FAB")),
        IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")),
        IconProp("icon4", t("Icon 4", "Иконка 4")), IconProp("icon5", t("Icon 5", "Иконка 5")), IconProp("icon6", t("Icon 6", "Иконка 6")),
        IconProp("fabIcon", t("FAB icon", "Иконка FAB")),
    ),
    mapOf("color" to "standard", "type" to "floating", "orientation" to "h", "count" to "4", "selected" to "1", "fab" to "true",
        "icon1" to "Edit", "icon2" to "Mic", "icon3" to "Share", "icon4" to "Search", "icon5" to "Star", "icon6" to "MoreVert", "fabIcon" to "Add"),
    visibleIf = { p, v ->
        when {
            p.key == "orientation" -> v["type"] == "floating"
            p.key == "fabIcon" -> v.on("fab")
            p.key.startsWith("icon") -> (p.key.last() - '0') <= v.num("count", 4f).toInt()
            else -> true
        }
    },
) { v ->
    val vibrant = v["color"] == "vibrant"
    val bg = if (vibrant) M3.primaryContainer else M3.surfaceContainer
    val fg = if (vibrant) M3.onPrimaryContainer else M3.onSurfaceVariant
    val icons = listOf(Icons.Outlined.Edit, Icons.Outlined.Mic, Icons.Outlined.Share, Icons.Outlined.Search, Icons.Outlined.Star, Icons.Outlined.MoreVert)
        .mapIndexed { i, d -> iconByName(v["icon${i + 1}"], d) }
    val n = v.num("count", 4f).toInt().coerceIn(2, 6)
    val sel = v.num("selected", 1f).toInt()
    val docked = v["type"] == "docked"
    val vertical = !docked && v["orientation"] == "v"
    val dir = if (vertical) LayoutDirection.VERTICAL else LayoutDirection.HORIZONTAL
    val outer = frame(tr("Toolbar", "Панель инструментов"), 0f, 0f, 10f, 10f, layout = hug(dir, gap = 8f, ph = 0f, pv = 0f))
    val bar = if (docked) frame("Bar", 0f, 0f, 412f, 64f, outer, fill = bg, layout = fixedLay(ph = 16f).copy(spaceBetween = true)).also { fill(it, w = true, h = true) }
    else frame("Bar", 0f, 0f, 10f, 64f, outer, fill = bg, radius = 32f, layout = hug(dir, gap = 4f, ph = 8f, pv = 8f), effects = elevation(3))
    for (k in 0 until n) {
        val on = k + 1 == sel
        val x = if (docked) 412f / (n + if (v.on("fab")) 1 else 0) * (k + 0.5f) - 24f else 0f
        val b = frame("Icon button", x, 8f, 48f, 48f, bar, fill = if (on) (if (vibrant) M3.primary else M3.secondaryContainer) else null, radius = if (on) 16f else 24f, layout = hug(ph = 12f, pv = 12f))
        icon(icons[k], 0f, 0f, b, if (on) (if (vibrant) M3.onPrimary else M3.onSecondaryContainer) else fg)
    }
    if (v.on("fab")) {
        val (fb, ff) = containerPair(if (vibrant) "vibrant" else "primary")
        val parent = if (docked) bar else outer
        val x = if (docked) 412f - 72f else 0f
        val fab = frame("FAB", x, if (docked) 4f else 0f, 56f, 56f, parent, fill = fb, radius = 16f, layout = hug(ph = 16f, pv = 16f), effects = if (docked) emptyList() else elevation(3))
        icon(iconByName(v["fabIcon"], Icons.Outlined.Add), 0f, 0f, fab, ff)
    }
}

val ParamLoading = ParamComponent(
    "p-loading", t("Loading indicator", "Индикатор загрузки"),
    listOf(ToggleProp("contained", t("In a container", "В контейнере")), NumberProp("size", t("Size", "Размер"), 24f, 160f), ChoiceProp("shape", t("Shape", "Фигура"), listOf("burst" to t("Soft burst", "Мягкий взрыв"), "cookie" to t("Cookie", "Печенье"), "pentagon" to t("Pentagon", "Пятиугольник"), "pill" to t("Pill", "Пилюля"), "sunny" to t("Sunny", "Солнце")))),
    mapOf("contained" to "true", "size" to "48", "shape" to "burst"),
) { v ->
    val d = v.num("size", 48f)
    val contained = v.on("contained")
    val inner = if (contained) d * 0.66f else d * 0.8f
    val f = frame(tr("Loading indicator", "Индикатор загрузки"), 0f, 0f, d, d, fill = if (contained) M3.primaryContainer else null, radius = d / 2f)
    val color = if (contained) M3.onPrimaryContainer else M3.primary
    val o = (d - inner) / 2f
    val shape = when (v["shape"]) {
        "cookie" -> Node(newId(), NodeType.STAR, "Shape", null, 0f, 0f, inner, inner, sides = 7, innerRatio = 0.82f, cornerRadius = inner * 0.12f, innerCorner = inner * 0.1f, fills = listOf(Fill(color)))
        "pentagon" -> Node(newId(), NodeType.POLYGON, "Shape", null, 0f, 0f, inner, inner, sides = 5, cornerRadius = inner * 0.14f, fills = listOf(Fill(color)))
        "pill" -> Node(newId(), NodeType.RECT, "Shape", null, 0f, 0f, inner, inner * 0.6f, cornerRadius = inner * 0.3f, rotation = -45f, fills = listOf(Fill(color)))
        "sunny" -> Node(newId(), NodeType.STAR, "Shape", null, 0f, 0f, inner, inner, sides = 8, innerRatio = 0.84f, cornerRadius = inner * 0.08f, innerCorner = inner * 0.04f, fills = listOf(Fill(color)))
        else -> Node(newId(), NodeType.STAR, "Shape", null, 0f, 0f, inner, inner, sides = 10, innerRatio = 0.72f, cornerRadius = inner * 0.06f, innerCorner = inner * 0.05f, fills = listOf(Fill(color)))
    }
    node(shape, o, o + (if (v["shape"] == "pill") inner * 0.2f else 0f), f)
}

val ParamNavbar = ParamComponent(
    "p-navbar", t("Navigation bar", "Панель навигации"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("baseline" to t("Baseline", "Обычная"), "flexible" to t("Flexible (M3E)", "Гибкая (M3E)"))),
        NumberProp("count", t("Destinations", "Разделов"), 3f, 5f),
        NumberProp("selected", t("Selected", "Выбран"), 1f, 5f),
        ToggleProp("labels", t("Labels", "Подписи")),
        ToggleProp("badge", t("Badge on the second item", "Значок на втором")),
        NumberProp("width", t("Width", "Ширина"), 320f, 900f),
    ),
    mapOf("style" to "baseline", "count" to "4", "selected" to "1", "labels" to "true", "badge" to "false", "width" to "412"),
) { v ->
    val all = listOf(Icons.Outlined.Home to tr("Home", "Главная"), Icons.Outlined.Search to tr("Search", "Поиск"), Icons.Outlined.Notifications to tr("Alerts", "Уведомл."), Icons.Outlined.Person to tr("Profile", "Профиль"), Icons.Outlined.Settings to tr("Settings", "Настройки"))
    val n = v.num("count", 4f).toInt().coerceIn(3, 5)
    val sel = v.num("selected", 1f).toInt().coerceIn(1, n) - 1
    val w = v.num("width", 412f)
    val flexible = v["style"] == "flexible"
    val labels = v.on("labels")
    val h = if (flexible || !labels) 64f else 80f
    // Auto layout like the Figma kit: destinations share the width equally (Fill), the bar stretches, icons stay 24 dp
    val f = frame(tr("Navigation bar", "Панель навигации"), 0f, 0f, w, h, fill = M3.surfaceContainer, layout = fixedLay(gap = 0f, ph = 0f))
    val cw = w / n
    for (i in 0 until n) {
        val (ic, l) = all[i]
        val on = i == sel
        val fg = if (on) M3.onSecondaryContainer else M3.onSurfaceVariant
        if (flexible) {
            // Horizontal item: a 40 dp pill, 16 dp padding, label beside the icon
            val slot = frame("Destination", 0f, 0f, cw, h, f, layout = fixedLay()); fill(slot, w = true, h = true)
            val pill = frame("Item", 0f, 0f, 10f, 40f, slot, fill = if (on) M3.secondaryContainer else null, radius = 20f, layout = hug(gap = 4f, ph = 16f, pv = 8f))
            val ib = frame("Icon", 0f, 0f, 24f, 24f, pill, layout = fixedLay())
            icon(ic, 0f, 0f, ib, fg)
            if (v.on("badge") && i == 1) absolute(dot("Badge", 18f, 0f, 6f, ib, M3.error))
            if (labels) text("Label", 0f, 0f, l, pill, 12f, 500, if (on) M3.secondary else M3.onSurfaceVariant)
        } else {
            // Vertical item: 64 × 32 indicator, 4 dp to the label (Label medium)
            val slot = frame("Destination", 0f, 0f, cw, h, f, layout = fixedLay(LayoutDirection.VERTICAL, gap = 4f, pv = if (labels) 12f else 16f).copy(justify = LayoutAlign.START))
            fill(slot, w = true, h = true)
            val ind = frame("Active indicator", 0f, 0f, 64f, 32f, slot, fill = if (on) M3.secondaryContainer else null, radius = 16f, layout = fixedLay())
            icon(ic, 0f, 0f, ind, fg)
            if (v.on("badge") && i == 1) absolute(dot("Badge", 38f, 4f, 6f, ind, M3.error))
            if (labels) text("Label", 0f, 0f, l, slot, 12f, if (on) 700 else 500, if (on) M3.onSurface else M3.onSurfaceVariant)
        }
    }
}

val ParamButtonGroup = ParamComponent(
    "p-button-group", t("Button group", "Группа кнопок"),
    listOf(
        ChoiceProp("type", t("Type", "Тип"), listOf("standard" to t("Standard", "Обычная"), "connected" to t("Connected", "Соединённая"))),
        ChoiceProp("size", t("Size", "Размер"), sizes.take(4)),
        NumberProp("count", t("Buttons", "Кнопок"), 2f, 5f),
        NumberProp("selected", t("Selected", "Выбрана"), 0f, 5f),
        ToggleProp("icons", t("Icons", "Иконки")),
        TextProp("labels", t("Labels (comma separated)", "Подписи (через запятую)")),
        IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")),
        IconProp("icon4", t("Icon 4", "Иконка 4")), IconProp("icon5", t("Icon 5", "Иконка 5")),
    ),
    mapOf("type" to "connected", "size" to "s", "count" to "3", "selected" to "2", "icons" to "false", "labels" to "",
        "icon1" to "Home", "icon2" to "Star", "icon3" to "Search", "icon4" to "Person", "icon5" to "Settings"),
    visibleIf = { p, v ->
        when {
            p.key == "labels" -> !v.on("icons")
            p.key != "icons" && p.key.startsWith("icon") -> v.on("icons") && (p.key.last() - '0') <= v.num("count", 3f).toInt()
            else -> true
        }
    },
) { v ->
    val i = sizeIndex[v["size"]] ?: 1
    val h = listOf(32f, 40f, 56f, 96f)[i]
    val fs = listOf(14f, 14f, 16f, 24f)[i]
    val n = v.num("count", 3f).toInt().coerceIn(2, 5)
    val sel = v.num("selected", 2f).toInt()
    val connected = v["type"] == "connected"
    val own = v["labels"].orEmpty().split(',').map { it.trim() }
    val labels = listOf(tr("Day", "День"), tr("Week", "Неделя"), tr("Month", "Месяц"), tr("Year", "Год"), tr("All", "Всё"))
        .mapIndexed { i, d -> own.getOrNull(i)?.ifEmpty { null } ?: d }
    val icons = listOf(Icons.Outlined.Home, Icons.Outlined.Star, Icons.Outlined.Search, Icons.Outlined.Person, Icons.Outlined.Settings)
        .mapIndexed { i, d -> iconByName(v["icon${i + 1}"], d) }
    val row = frame(tr("Button group", "Группа кнопок"), 0f, 0f, 10f, 10f, layout = hug(gap = if (connected) 2f else 8f, ph = 0f, pv = 0f))
    for (k in 0 until n) {
        val on = k + 1 == sel
        val inner = if (on) h / 2f else listOf(4f, 8f, 8f, 16f)[i]
        val b = frame(labels[k], 0f, 0f, 10f, h, row, fill = if (on) M3.primary else if (connected) M3.surfaceHigh else M3.secondaryContainer, radius = if (connected) inner else if (on) listOf(12f, 12f, 16f, 28f)[i] else h / 2f,
            layout = hug(gap = 8f, ph = listOf(12f, 16f, 24f, 48f)[i], pv = (h - fs * 1.2f) / 2f))
        if (connected) {
            val full = h / 2f
            nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(if (k == 0) full else inner, if (k == n - 1) full else inner, if (k == n - 1) full else inner, if (k == 0) full else inner))
        }
        val fg = if (on) M3.onPrimary else if (connected) M3.onSurfaceVariant else M3.onSecondaryContainer
        if (v.on("icons")) icon(icons[k], 0f, 0f, b, fg, if (h > 60f) 32f else 20f)
        else {
            if (on && connected) icon(Icons.Outlined.Check, 0f, 0f, b, fg, 18f)
            text("Label", 0f, 0f, labels[k], b, fs, 500, fg)
        }
    }
}

val ParamFabMenu = ParamComponent(
    "p-fab-menu", t("FAB menu", "Меню FAB"),
    listOf(NumberProp("count", t("Items", "Пунктов"), 2f, 6f), ChoiceProp("color", t("Colour", "Цвет"), containerColors.take(3))),
    mapOf("count" to "3", "color" to "primary"),
) { v ->
    val (bg, fg) = containerPair(v["color"])
    val solid = when (v["color"]) { "secondary" -> M3.secondaryContainer; "tertiary" -> M3.tertiaryContainer; else -> M3.primary }
    val solidFg = when (v["color"]) { "secondary" -> M3.onSecondaryContainer; "tertiary" -> M3.onTertiaryContainer; else -> M3.onPrimary }
    val items = listOf(Icons.Outlined.Edit to tr("Note", "Заметка"), Icons.Outlined.Person to tr("Contact", "Контакт"), Icons.Outlined.Star to tr("Favorite", "Избранное"), Icons.Outlined.Share to tr("Share", "Поделиться"), Icons.Outlined.Mic to tr("Voice", "Голос"), Icons.Outlined.Search to tr("Search", "Поиск"))
    val col = frame(tr("FAB menu", "Меню FAB"), 0f, 0f, 10f, 10f, layout = hug(LayoutDirection.VERTICAL, gap = 4f, ph = 0f, pv = 0f).copy(align = LayoutAlign.END))
    items.take(v.num("count", 3f).toInt().coerceIn(2, 6)).forEach { (ic, l) ->
        val f = frame(l, 0f, 0f, 10f, 56f, col, fill = bg, radius = 28f, layout = hug(gap = 12f, ph = 24f, pv = 16f))
        icon(ic, 0f, 0f, f, fg)
        text("Label", 0f, 0f, l, f, 16f, 500, fg)
    }
    val close = frame("Close", 0f, 0f, 56f, 56f, col, fill = solid, radius = 28f, layout = hug(ph = 16f, pv = 16f), effects = elevation(3))
    icon(Icons.Outlined.Close, 0f, 0f, close, solidFg)
}

val ParamCard = ParamComponent(
    "p-card", t("Card", "Карточка"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("elevated" to t("Elevated", "Приподнятая"), "filled" to t("Filled", "Заливная"), "outlined" to t("Outlined", "Контурная"))),
        ToggleProp("media", t("Media", "Изображение")),
        TextProp("title", t("Title", "Заголовок")),
        TextProp("body", t("Text", "Текст")),
        ToggleProp("button", t("Button", "Кнопка")),
        NumberProp("width", t("Width", "Ширина"), 200f, 480f),
    ),
    mapOf("style" to "elevated", "media" to "true", "title" to "Weekend in Kazan", "body" to "Two days, three museums and a lot of tea.", "button" to "true", "width" to "300"),
) { v ->
    val w = v.num("width", 300f)
    val bg = when (v["style"]) { "filled" -> M3.surfaceHighest; "outlined" -> M3.surface; else -> M3.surfaceLow }
    val col = frame(tr("Card", "Карточка"), 0f, 0f, w, 10f, fill = bg, radius = 12f, clip = true,
        stroke = if (v["style"] == "outlined") StrokeStyle(M3.outlineVariant, 1f, align = 1) else null,
        effects = if (v["style"] == "elevated") elevation(1) else emptyList(),
        layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 0f, 0f, LayoutAlign.START, true))
    if (v.on("media")) fill(rect("Media", 0f, 0f, w, w * 0.5f, col, M3.tertiaryContainer))
    val content = frame("Content", 0f, 0f, w, 10f, col, layout = AutoLayout(LayoutDirection.VERTICAL, 8f, 16f, 16f, LayoutAlign.START, hug = false, hugW = false, hugH = true))
    fill(content)
    fill(text("Title", 0f, 0f, v["title"].orEmpty(), content, 22f, 400, M3.onSurface, width = w - 32f))
    if (v["body"].orEmpty().isNotBlank()) fill(text("Body", 0f, 0f, v["body"].orEmpty(), content, 14f, 400, M3.onSurfaceVariant, width = w - 32f))
    if (v.on("button")) {
        val b = frame("Button", 0f, 0f, 10f, 40f, content, fill = M3.primary, radius = 20f, layout = hug(ph = 24f, pv = 11.6f))
        text("Label", 0f, 0f, tr("Book", "Забронировать"), b, 14f, 500, M3.onPrimary)
    }
}

val ParamTextField = ParamComponent(
    "p-text-field", t("Text field", "Поле ввода"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("filled" to t("Filled", "Заполненное"), "outlined" to t("Outlined", "Контурное"))),
        ChoiceProp("state", t("State", "Состояние"), listOf("default" to t("Default", "Обычное"), "focused" to t("Focused", "В фокусе"), "error" to t("Error", "Ошибка"))),
        TextProp("label", t("Label", "Подпись")),
        TextProp("value", t("Value", "Значение")),
        TextProp("supporting", t("Supporting text", "Подсказка")),
        ToggleProp("leading", t("Leading icon", "Иконка слева")),
        ToggleProp("trailing", t("Trailing icon", "Иконка справа")),
        NumberProp("width", t("Width", "Ширина"), 160f, 520f),
    ),
    mapOf("style" to "outlined", "state" to "default", "label" to "Email", "value" to "anna@mail.com", "supporting" to "", "leading" to "false", "trailing" to "true", "width" to "280"),
) { v ->
    val w = v.num("width", 280f)
    val st = v["state"]
    val filled = v["style"] == "filled"
    val accent = when (st) { "error" -> M3.error; "focused" -> M3.primary; else -> M3.onSurfaceVariant }
    val sup = v["supporting"].orEmpty()
    val label = v["label"].orEmpty()
    // The field is a column: the 56 dp box (fills the width) and the supporting text under it, 4 dp apart
    val col = frame(tr("Text field", "Поле ввода"), 0f, 0f, w, 56f, clip = false, layout = fixedW(gap = 4f))
    val boxLay = fixedLay(LayoutDirection.VERTICAL, align = LayoutAlign.START)
    val box = if (filled) frame("Container", 0f, 0f, w, 56f, col, fill = M3.surfaceHighest, layout = boxLay)
    else frame("Container", 0f, 0f, w, 56f, col, radius = 4f, clip = false, layout = boxLay,
        stroke = StrokeStyle(if (st == "default") M3.outline else accent, if (st == "default") 1f else 2f, align = 1))
    if (filled) nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(4f, 4f, 0f, 0f))
    fill(box)
    // Icons 12 dp from the edges, 16 dp to the text; with no icon the text sits 16 dp in
    val row = frame("Row", 0f, 0f, w, 55f, box, layout = fixedLay(gap = 16f, ph = 0f)); fill(row, w = true, h = true)
    spacerFixed(row, if (v.on("leading")) 12f else 0f).also { if (!v.on("leading")) nodes[nodes.lastIndex] = nodes.last().copy(w = 0.01f) }
    if (v.on("leading")) icon(Icons.Outlined.Search, 0f, 0f, row, M3.onSurfaceVariant)
    val content = frame("Content", 0f, 0f, 200f, 48f, row, layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 0f, 0f, LayoutAlign.START, hug = false, justify = LayoutAlign.CENTER))
    fill(content, w = true, h = true)
    if (filled) fill(text("Label", 0f, 0f, label, content, 12f, 400, accent, width = 200f))
    fill(text("Value", 0f, 0f, v["value"].orEmpty(), content, 16f, 400, M3.onSurface, width = 200f))
    if (v.on("trailing")) icon(if (st == "error") Icons.Outlined.Info else Icons.Outlined.Close, 0f, 0f, row, if (st == "error") M3.error else M3.onSurfaceVariant)
    spacerFixed(row, if (v.on("trailing")) 12f else 0f).also { if (!v.on("trailing")) nodes[nodes.lastIndex] = nodes.last().copy(w = 0.01f) }
    if (filled) {
        // Active indicator: 1 dp, 2 dp when focused or in error; stretches with the field
        fill(rect("Indicator", 0f, 0f, w, if (st == "default") 1f else 2f, box, accent))
    } else if (label.isNotEmpty()) {
        // The label sits in the outline's notch (Body small), pinned to the left like the kit
        val lx = if (v.on("leading")) 52f else 16f
        absolute(rect("Label background", lx - 4f, -8f, label.length * 6.6f + 8f, 16f, box, M3.surface))
        absolute(text("Label", lx, -9f, label, box, 12f, 400, accent))
    }
    if (sup.isNotBlank()) {
        val s = frame("Supporting", 0f, 0f, w, 16f, col, layout = fixedW(ph = 16f)); fill(s)
        fill(text("Supporting", 0f, 0f, sup, s, 12f, 400, if (st == "error") M3.error else M3.onSurfaceVariant, width = w - 32f))
    }
}

val ParamTopBar = ParamComponent(
    "p-top-bar", t("Top app bar", "Верхняя панель"),
    listOf(
        ChoiceProp("size", t("Size", "Размер"), listOf("small" to t("Small", "Малая"), "center" to t("Centered", "По центру"), "medium" to t("Medium", "Средняя"), "large" to t("Large", "Большая"))),
        TextProp("title", t("Title", "Заголовок")),
        TextProp("subtitle", t("Subtitle", "Подзаголовок")),
        ChoiceProp("nav", t("Navigation icon", "Иконка навигации"), listOf("back" to t("Back", "Назад"), "menu" to t("Menu", "Меню"), "none" to t("None", "Нет"))),
        NumberProp("actions", t("Actions", "Действий"), 0f, 3f),
        NumberProp("width", t("Width", "Ширина"), 320f, 900f),
    ),
    mapOf("size" to "small", "title" to "Messages", "subtitle" to "", "nav" to "back", "actions" to "2", "width" to "412"),
) { v ->
    val w = v.num("width", 412f)
    val size = v["size"]
    val sub = v["subtitle"].orEmpty()
    val h = when (size) { "medium" -> 112f; "large" -> 152f; else -> 64f }
    val f = frame(tr("Top app bar", "Верхняя панель"), 0f, 0f, w, h, fill = M3.surface, layout = fixedLay(LayoutDirection.VERTICAL, align = LayoutAlign.START).copy(justify = LayoutAlign.START))
    val navIcon = when (v["nav"]) { "menu" -> Icons.Outlined.Menu; "none" -> null; else -> Icons.AutoMirrored.Outlined.ArrowBack }
    val acts = listOf(Icons.Outlined.Search, Icons.Outlined.MoreVert, Icons.Outlined.Notifications)
    val na = v.num("actions", 2f).toInt().coerceIn(0, 3)
    val title = v["title"].orEmpty()
    // The 64 dp row: 4 dp padding, 48 dp icon buttons (24 dp icons), the title fills what's left (Title large)
    val row = frame("Row", 0f, 0f, w, 64f, f, layout = fixedLay(gap = 4f, ph = 4f)); fill(row)
    val centred = size == "center"
    val side = maxOf(48f, na * 48f + (na - 1).coerceAtLeast(0) * 4f)
    val lead = frame("Leading", 0f, 0f, if (centred) side else 48f, 48f, row, layout = fixedLay().copy(justify = LayoutAlign.START))
    if (navIcon != null) iconButton(navIcon, lead, M3.onSurface) else nodes[nodes.indexOfLast { it.id == lead }] = nodes.last { it.id == lead }.copy(w = 12f)
    if (size == "small" || centred) {
        val t = frame("Titles", 0f, 0f, 200f, 48f, row, layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 0f, 0f, if (centred) LayoutAlign.CENTER else LayoutAlign.START, hug = false, justify = LayoutAlign.CENTER))
        fill(t, w = true, h = true)
        fill(text("Title", 0f, 0f, title, t, 22f, 400, M3.onSurface, width = 200f, align = if (centred) TextAlignment.CENTER else TextAlignment.LEFT))
        if (sub.isNotBlank()) fill(text("Subtitle", 0f, 0f, sub, t, 12f, 400, M3.onSurfaceVariant, width = 200f, align = if (centred) TextAlignment.CENTER else TextAlignment.LEFT))
    } else spacer(row)
    val trail = frame("Trailing", 0f, 0f, if (centred) side else 10f, 48f, row, layout = if (centred) fixedLay(gap = 4f).copy(justify = LayoutAlign.END) else hug(gap = 4f, ph = 0f, pv = 0f))
    for (k in 0 until na) iconButton(acts[k], trail)
    if (size == "medium" || size == "large") {
        // Headline at the bottom: 16 dp in, 24 / 28 dp above the bottom edge (Headline small / medium)
        val hb = frame("Headline", 0f, 0f, w, h - 64f, f, layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 16f, 0f, LayoutAlign.START, hug = false, justify = LayoutAlign.END))
        fill(hb, w = true, h = true)
        fill(text("Title", 0f, 0f, title, hb, if (size == "large") 28f else 24f, 400, M3.onSurface, width = w - 32f))
        if (sub.isNotBlank()) fill(text("Subtitle", 0f, 0f, sub, hb, if (size == "large") 16f else 14f, 400, M3.onSurfaceVariant, width = w - 32f))
        frame("Gap", 0f, 0f, 1f, if (size == "large") 28f else 24f, hb)
    }
}

val ParamComponents: List<ParamComponent> by lazy {
    listOf(
        ParamButton, ParamIconButton, ParamFab, ParamChip, ParamSwitch, ParamCheckbox, ParamProgress, ParamSlider,
        ParamToolbar, ParamLoading, ParamNavbar, ParamButtonGroup, ParamFabMenu, ParamCard, ParamTextField, ParamTopBar,
    ) + IosParams + OneUiParams
}

/** Every kit: Material 3, iOS 26 and One UI. */
val AllLibrary: List<LibItem> by lazy { M3Library + IosLibrary + OneUiLibrary }

/** Library items that are presets of a configurable component (same key, title and place in the catalogue). */
private val ParamPresets: Map<String, Pair<ParamComponent, Map<String, String>>> = mapOf(
    "btn-filled" to (ParamButton to mapOf("style" to "filled", "label" to "Continue")),
    "btn-tonal" to (ParamButton to mapOf("style" to "tonal", "label" to "Save draft")),
    "btn-outlined" to (ParamButton to mapOf("style" to "outlined", "label" to "Cancel")),
    "btn-elevated" to (ParamButton to mapOf("style" to "elevated", "label" to "Add to cart")),
    "btn-text" to (ParamButton to mapOf("style" to "text", "label" to "Learn more")),
    "btn-icon" to (ParamButton to mapOf("style" to "filled", "showIcon" to "true", "label" to "Compose")),
    "m3e-toggle-buttons" to (ParamButton to mapOf("toggle" to "true", "selected" to "true", "label" to "Following", "showIcon" to "true", "icon" to "Check")),
    "m3e-square-buttons" to (ParamButton to mapOf("shape" to "square", "size" to "m", "label" to "Label")),
    "m3e-icon-button-sizes" to (ParamIconButton to mapOf("size" to "m", "width" to "wide")),
    "fab" to (ParamFab to emptyMap()),
    "fab-small" to (ParamFab to mapOf("size" to "s", "color" to "secondary", "icon" to "Edit")),
    "fab-large" to (ParamFab to mapOf("size" to "xl")),
    "fab-extended" to (ParamFab to mapOf("extended" to "true", "icon" to "Edit")),
    "m3e-extended-fab-sizes" to (ParamFab to mapOf("extended" to "true", "size" to "l", "color" to "tertiary", "icon" to "Edit")),
    "chip-assist" to (ParamChip to mapOf("type" to "assist", "label" to "Share")),
    "chip-input" to (ParamChip to mapOf("type" to "input", "label" to "anna@mail.com", "showIcon" to "false")),
    "chip-suggestion" to (ParamChip to mapOf("type" to "suggestion", "label" to "Sounds good!", "showIcon" to "false")),
    "switch" to (ParamSwitch to emptyMap()),
    "checkbox" to (ParamCheckbox to emptyMap()),
    "slider" to (ParamSlider to emptyMap()),
    "m3e-wavy-slider" to (ParamSlider to mapOf("wavy" to "true")),
    "m3e-slider-inset" to (ParamSlider to mapOf("size" to "l", "showIcon" to "true", "value" to "60")),
    "progress-linear" to (ParamProgress to emptyMap()),
    "progress-circular" to (ParamProgress to mapOf("type" to "circular", "value" to "70")),
    "m3e-wavy-linear" to (ParamProgress to mapOf("wavy" to "true")),
    "m3e-wavy-circular" to (ParamProgress to mapOf("type" to "circular", "wavy" to "true", "value" to "72")),
    "m3e-loading" to (ParamLoading to emptyMap()),
    "m3e-floating-toolbar" to (ParamToolbar to emptyMap()),
    "m3e-floating-toolbar-vibrant" to (ParamToolbar to mapOf("color" to "vibrant", "fab" to "false", "selected" to "2")),
    "m3e-docked-toolbar" to (ParamToolbar to mapOf("type" to "docked", "count" to "4", "selected" to "0")),
    "navbar" to (ParamNavbar to emptyMap()),
    "m3e-navbar" to (ParamNavbar to mapOf("style" to "flexible", "width" to "600")),
    "connected" to (ParamButtonGroup to emptyMap()),
    "m3e-button-group" to (ParamButtonGroup to mapOf("type" to "standard", "icons" to "true", "size" to "m")),
    "m3e-fab-menu" to (ParamFabMenu to emptyMap()),
    "card-elevated" to (ParamCard to emptyMap()),
    "card-filled" to (ParamCard to mapOf("style" to "filled", "media" to "false")),
    "card-outlined" to (ParamCard to mapOf("style" to "outlined")),
    "tf-filled" to (ParamTextField to mapOf("style" to "filled", "state" to "focused", "trailing" to "false")),
    "tf-outlined" to (ParamTextField to mapOf("label" to "Name", "value" to "Anna Smirnova")),
    "tf-error" to (ParamTextField to mapOf("state" to "error", "label" to "Password", "value" to "••••••", "supporting" to "At least 8 characters")),
    "topbar" to (ParamTopBar to emptyMap()),
    "topbar-large" to (ParamTopBar to mapOf("size" to "large", "title" to "Good morning", "nav" to "menu", "actions" to "1")),
)

/** Russian defaults for preset texts (props are plain strings, chosen in the user's language at insert time). */
private fun localizePreset(m: Map<String, String>): Map<String, String> = m.mapValues { (k, v) ->
    if (k !in setOf("label", "title", "body", "value", "supporting", "subtitle", "items", "message", "action", "placeholder", "header", "footer", "app", "details")) v
    else when (v) {
        // iOS kit
        "Done" -> tr("Done", "Готово"); "Add" -> tr("Add", "Добавить"); "Edit" -> tr("Edit", "Изменить"); "Guests" -> tr("Guests", "Гости")
        "Day,Week,Month,Year" -> tr("Day,Week,Month,Year", "День,Неделя,Месяц,Год"); "Library" -> tr("Library", "Медиатека"); "Details" -> tr("Details", "Подробно")
        "Search" -> tr("Search", "Поиск"); "Connections" -> tr("Connections", "Подключения"); "Choose how often to sync." -> tr("Choose how often to sync.", "Выберите, как часто синхронизировать.")
        "Small,Medium,Large,Extra Large,Huge,Gigantic" -> tr("Small,Medium,Large,Extra Large,Huge,Gigantic", "Мини,Маленький,Средний,Большой,Огромный,Гигантский")
        "Allow notifications?" -> tr("Allow notifications?", "Разрешить уведомления?"); "Get alerts about new messages and updates." -> tr("Get alerts about new messages and updates.", "Узнавайте о новых сообщениях и обновлениях.")
        "Allow" -> tr("Allow", "Разрешить"); "Share this photo" -> tr("Share this photo", "Поделиться фото")
        "Copy Link,Save to Files,Delete" -> tr("Copy Link,Save to Files,Delete", "Скопировать ссылку,Сохранить в Файлы,Удалить")
        "Copy,Share,Favorite,Delete" -> tr("Copy,Share,Favorite,Delete", "Скопировать,Поделиться,В избранное,Удалить")
        "New Event" -> tr("New Event", "Новое событие"); "Anna" -> tr("Anna", "Анна")
        "See you at 7 by the river 🙂" -> tr("See you at 7 by the river 🙂", "Увидимся в 7 у реки 🙂")
        "Continue" -> tr("Continue", "Продолжить"); "Save draft" -> tr("Save draft", "Черновик"); "Cancel" -> tr("Cancel", "Отмена")
        "Add to cart" -> tr("Add to cart", "В корзину"); "Learn more" -> tr("Learn more", "Подробнее"); "Compose" -> tr("Compose", "Написать")
        "Following" -> tr("Following", "Подписка"); "Label", "Button" -> tr("Label", "Кнопка"); "Share" -> tr("Share", "Поделиться")
        "Sounds good!" -> tr("Sounds good!", "Звучит отлично!"); "Remember me" -> tr("Remember me", "Запомнить меня")
        "Weekend in Kazan" -> tr("Weekend in Kazan", "Выходные в Казани"); "Two days, three museums and a lot of tea." -> tr("Two days, three museums and a lot of tea.", "Два дня, три музея и много чая.")
        "Email" -> tr("Email", "Почта"); "Name" -> tr("Name", "Имя"); "Anna Smirnova" -> tr("Anna Smirnova", "Анна Смирнова"); "Password" -> tr("Password", "Пароль")
        "At least 8 characters" -> tr("At least 8 characters", "Минимум 8 символов"); "Messages" -> tr("Messages", "Сообщения"); "Good morning" -> tr("Good morning", "Доброе утро")
        "Chip" -> tr("Chip", "Чип")
        else -> oneUiRu[v]?.let { tr(v, it) } ?: v
    }
}

fun LibItem.startProps(): Map<String, String> = param?.let { localizePreset(it.defaults + preset) } ?: emptyMap()

val M3Library: List<LibItem> by lazy {
    StaticLibrary.map { item ->
        val pp = ParamPresets[item.key] ?: return@map item
        val (comp, preset) = pp
        lateinit var self: LibItem
        self = LibItem(item.key, item.category, item.title, item.note, { o -> comp.build(o, self.startProps()) }, comp, preset)
        self
    } + listOf(
        // A few configurable components that had no static counterpart
        LibItem("p-icon-button", LibCategory.BUTTONS, { tr("Icon button", "Кнопка-иконка") }, { tr("Fully configurable", "Полностью настраивается") }, { o -> ParamIconButton.build(o, ParamIconButton.defaults) }, ParamIconButton),
        LibItem("p-chip-filter", LibCategory.CHIPS, { tr("Filter chip", "Чип-фильтр") }, { tr("Selected state", "Выбранное состояние") }, { o -> ParamChip.build(o, ParamChip.defaults + mapOf("type" to "filter", "selected" to "true", "showIcon" to "false", "label" to tr("Design", "Дизайн"))) }, ParamChip, mapOf("type" to "filter", "selected" to "true", "showIcon" to "false", "label" to "Design")),
    )
}
