// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.ui.components.sheetWindow
import app.maket.model.Document
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.allEffects
import app.maket.model.applyConstraints
import app.maket.model.descendantIds
import app.maket.model.rotateSubtree
import app.maket.model.translateSubtrees
import app.maket.model.withSize
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.LazyColumn
import app.maket.ui.icons.MaketIcons
import app.maket.ui.tr
import kotlin.math.abs

/** What one step of the history did, worked out from the file before and after it. */
internal enum class Did(val en: String, val ru: String, val icon: ImageVector) {
    ADD("Added", "Добавлено", Icons.Outlined.Add),
    DELETE("Deleted", "Удалено", Icons.Outlined.Delete),
    GROUP("Grouped", "Собрано вместе", MaketIcons.Group),
    UNGROUP("Ungrouped", "Разгруппировано", Icons.Outlined.LayersClear),
    PARTS("Component settings", "Настройки компонента", Icons.Outlined.Tune),
    TEXT("Text", "Текст", Icons.Outlined.TextFields),
    FILL("Colour", "Цвет", MaketIcons.Fill),
    STROKE("Stroke", "Обводка", MaketIcons.Stroke),
    EFFECTS("Effects", "Эффекты", MaketIcons.Effects),
    FONT("Font", "Шрифт", Icons.Outlined.TextFields),
    CORNERS("Corners", "Углы", MaketIcons.Corner),
    OPACITY("Opacity", "Непрозрачность", MaketIcons.Opacity),
    SOLID("3D and tilt", "3D и наклон", Icons.Outlined.Transform),
    IMAGE("Picture", "Картинка", MaketIcons.Image),
    LAYOUT("Auto layout", "Автолэйаут", MaketIcons.AutoLayout),
    MOTION("Animation", "Анимация", Icons.Outlined.Animation),
    PROTOTYPE("Interaction", "Взаимодействие", Icons.Outlined.TouchApp),
    VISIBLE("Shown or hidden", "Показано или скрыто", Icons.Outlined.Visibility),
    LOCK("Locked or unlocked", "Закреплено или откреплено", Icons.Outlined.Lock),
    NAME("Renamed", "Переименовано", Icons.Outlined.Edit),
    ROTATE("Turned", "Повёрнуто", Icons.Outlined.RotateRight),
    SIZE("Resized", "Размер изменён", MaketIcons.Size),
    MOVE("Moved", "Перемещено", Icons.Outlined.OpenWith),
    ORDER("Order", "Порядок слоёв", MaketIcons.Layers),
    SHAPE("Shape", "Форма", MaketIcons.Vector),
    PAGE("Page", "Страница", Icons.Outlined.Description),
    FILE("File", "Файл", Icons.Outlined.Palette),
}

internal class Step(val did: Did, val what: String, val before: Node? = null, val after: Node? = null, val count: Int = 0)

private fun own(p: Map<String, String>) = p.filterKeys { !it.startsWith("_") }
private fun differ(a: Float, b: Float) = abs(a - b) > 0.05f

/** The most telling difference between two states of one layer; null when only its insides differ. */
private fun didTo(a: Node, b: Node): Did? = when {
    own(a.libProps) != own(b.libProps) || a.propValues != b.propValues || a.mainId != b.mainId || a.isComponent != b.isComponent -> Did.PARTS
    a.text != b.text -> Did.TEXT
    a.fills != b.fills -> Did.FILL
    a.strokes != b.strokes -> Did.STROKE
    a.allEffects() != b.allEffects() || a.blend != b.blend -> Did.EFFECTS
    differ(a.fontSize, b.fontSize) || a.fontWeight != b.fontWeight || a.italic != b.italic || a.font != b.font || a.fontFamily != b.fontFamily || a.textAlign != b.textAlign ||
        differ(a.letterSpacing, b.letterSpacing) || differ(a.lineHeight, b.lineHeight) || a.textDecoration != b.textDecoration || a.textCase != b.textCase -> Did.FONT
    differ(a.cornerRadius, b.cornerRadius) && !(differ(a.w, b.w) || differ(a.h, b.h)) || a.cornerRadii != b.cornerRadii || a.cornerSmoothing != b.cornerSmoothing -> Did.CORNERS
    a.opacity != b.opacity -> Did.OPACITY
    a.tiltX != b.tiltX || a.tiltY != b.tiltY || a.camera != b.camera || a.depth != b.depth || a.bevel != b.bevel || a.gloss != b.gloss || a.depthShade != b.depthShade || a.depthColor != b.depthColor || a.lightDir != b.lightDir -> Did.SOLID
    a.imageId != b.imageId || a.video != b.video || a.imageScale != b.imageScale || a.exposure != b.exposure || a.contrast != b.contrast || a.saturation != b.saturation || a.temperature != b.temperature || a.adjust != b.adjust || a.chromaKey != b.chromaKey -> Did.IMAGE
    a.motion != b.motion || a.timeline != b.timeline || a.trim != b.trim -> Did.MOTION
    a.interactions != b.interactions || a.reaction != b.reaction || a.overflow != b.overflow || a.scrollFixed != b.scrollFixed || a.scrollSticky != b.scrollSticky || a.overlay != b.overlay -> Did.PROTOTYPE
    a.visible != b.visible -> Did.VISIBLE
    a.locked != b.locked -> Did.LOCK
    a.name != b.name -> Did.NAME
    differ(a.rotation, b.rotation) -> Did.ROTATE
    a.sides != b.sides || a.innerRatio != b.innerRatio || a.arcStart != b.arcStart || a.arcSweep != b.arcSweep || a.arcRatio != b.arcRatio -> Did.SHAPE
    differ(a.w, b.w) || differ(a.h, b.h) -> Did.SIZE
    a.layout != b.layout -> Did.LAYOUT
    a.points != b.points || a.segs != b.segs -> Did.SHAPE
    differ(a.x, b.x) || differ(a.y, b.y) -> Did.MOVE
    a.parentId != b.parentId -> Did.ORDER
    else -> null
}

private fun label(n: Node) = if (n.type == NodeType.TEXT && n.text.isNotBlank()) "«${n.text.replace('\n', ' ').trim().take(32)}»" else n.name

private fun layers(n: Int) = tr("$n layers", "слоёв: $n")

/** What happened between [a] and [b]. */
internal fun stepBetween(a: Document, b: Document): Step {
    if (a.pages.map { it.id } != b.pages.map { it.id }) {
        val new = b.pages.firstOrNull { p -> a.pages.none { it.id == p.id } }
        val gone = a.pages.firstOrNull { p -> b.pages.none { it.id == p.id } }
        return Step(if (new != null) Did.ADD else if (gone != null) Did.DELETE else Did.PAGE, tr("Page", "Страница") + " «${(new ?: gone ?: b.pages.first()).name}»")
    }
    for ((p, q) in a.pages.zip(b.pages)) {
        if (p.nodes === q.nodes || p.nodes == q.nodes) continue
        val was = p.nodes.associateBy { it.id }
        val now = q.nodes.associateBy { it.id }
        val added = q.nodes.filter { it.id !in was }
        val gone = p.nodes.filter { it.id !in now }
        if (added.isNotEmpty() && gone.isEmpty()) {
            val ids = added.map { it.id }.toSet()
            val roots = added.filter { it.parentId !in ids }
            // A new layer round the ones there already were
            roots.singleOrNull()?.let { r -> if (q.nodes.any { it.parentId == r.id && it.id in was }) return Step(Did.GROUP, r.name, after = r) }
            return Step(Did.ADD, roots.singleOrNull()?.let(::label) ?: layers(roots.size), after = roots.firstOrNull(), count = roots.size)
        }
        if (gone.isNotEmpty() && added.isEmpty()) {
            val ids = gone.map { it.id }.toSet()
            val roots = gone.filter { it.parentId !in ids }
            if (roots.all { r -> p.nodes.any { it.parentId == r.id && it.id in now } }) return Step(Did.UNGROUP, roots.singleOrNull()?.name ?: layers(roots.size), before = roots.first())
            return Step(Did.DELETE, roots.singleOrNull()?.let(::label) ?: layers(roots.size), before = roots.first(), count = roots.size)
        }
        // The layer whose change says most; among equal ones the outermost
        var best: Did? = null
        val hit = ArrayList<Pair<Node, Node>>()
        for (n in q.nodes) {
            val o = was[n.id] ?: continue
            if (o === n) continue
            val d = didTo(o, n) ?: continue
            val top = best
            if (top == null || d < top) { best = d; hit.clear() }
            if (d == best) hit += o to n
        }
        val kind = best
        if (kind != null) {
            val ids = hit.map { it.second.id }.toSet()
            val roots = hit.filter { it.second.parentId !in ids }.ifEmpty { hit }
            val first = roots.first()
            return Step(kind, roots.singleOrNull()?.let { label(it.second) } ?: layers(roots.size), first.first, first.second, roots.size)
        }
        if (added.isNotEmpty()) return Step(Did.PARTS, label(added.first()))
        return Step(Did.ORDER, q.name)
    }
    if (a.pages != b.pages) return Step(Did.PAGE, b.pages.zip(a.pages).firstOrNull { it.first != it.second }?.first?.name.orEmpty())
    return Step(Did.FILE, if (a.name != b.name) b.name else tr("Colours and styles", "Цвета и стили"))
}

// ------------------------------------------------------------------ the same once more

/** What the last step did can be done to other layers. */
private val again = setOf(
    Did.PARTS, Did.TEXT, Did.FILL, Did.STROKE, Did.EFFECTS, Did.FONT, Did.CORNERS, Did.OPACITY, Did.SOLID, Did.LAYOUT, Did.MOTION, Did.PROTOTYPE, Did.VISIBLE, Did.LOCK, Did.ROTATE, Did.SIZE, Did.MOVE, Did.SHAPE, Did.DELETE,
)

internal fun EditorState.lastStep(): Step? = historyDocs().let { (all, at) -> if (at > 0) stepBetween(all[at - 1], all[at]) else null }

internal fun EditorState.canRepeat(): Boolean = selection.isNotEmpty() && lastStep()?.let { it.did in again && (it.after != null && it.after.id !in selection || it.did == Did.DELETE) } == true

/** Does to the picked layers what was just done to another one. */
fun EditorState.repeatLast() {
    val step = lastStep()
    if (selection.isEmpty()) { toast(tr("Pick a layer to repeat it on", "Выберите слой, на котором повторить")); return }
    if (step == null || step.did !in again || step.after == null && step.did != Did.DELETE) { toast(tr("Nothing to repeat yet: change a layer first", "Повторять пока нечего: сначала измените слой")); return }
    if (step.did == Did.DELETE) { deleteSelection(); return }
    val a = step.before ?: return
    val b = step.after ?: return
    val ids = selection.filter { nodeMap[it]?.locked != true || step.did == Did.LOCK }
    var list = nodes
    for (id in ids) {
        val n = list.firstOrNull { it.id == id } ?: continue
        fun put(f: (Node) -> Node) { list = list.map { if (it.id == id) f(it) else it } }
        when (step.did) {
            Did.PARTS -> {
                val set = own(b.libProps).filter { (k, v) -> a.libProps[k] != v }
                if (n.libKey == b.libKey && n.libKey != null && set.isNotEmpty() && componentFor(n.libKey) != null) list = list.withComponentProps(id, componentFor(n.libKey)!!.defaults + n.libProps + set, ::fitTexts)
                else if (n.mainId == b.mainId && b.mainId != null) put { it.copy(propValues = it.propValues + b.propValues.filter { (k, v) -> a.propValues[k] != v }) }
            }
            Did.TEXT -> if (n.type == NodeType.TEXT) put { it.copy(text = b.text) }
            Did.FILL -> if (n.type != NodeType.GROUP) put { it.copy(fills = b.fills) }
            Did.STROKE -> put { it.copy(strokes = b.strokes) }
            Did.EFFECTS -> put { it.copy(effects = b.effects, shadow = b.shadow, blend = b.blend) }
            Did.FONT -> if (n.type == NodeType.TEXT) put {
                it.copy(
                    fontSize = b.fontSize.takeIf { differ(a.fontSize, b.fontSize) } ?: it.fontSize, fontWeight = b.fontWeight.takeIf { a.fontWeight != b.fontWeight } ?: it.fontWeight,
                    italic = if (a.italic != b.italic) b.italic else it.italic, font = if (a.font != b.font) b.font else it.font, fontFamily = if (a.fontFamily != b.fontFamily || a.font != b.font) b.fontFamily else it.fontFamily,
                    textAlign = if (a.textAlign != b.textAlign) b.textAlign else it.textAlign, letterSpacing = if (differ(a.letterSpacing, b.letterSpacing)) b.letterSpacing else it.letterSpacing,
                    lineHeight = if (differ(a.lineHeight, b.lineHeight)) b.lineHeight else it.lineHeight, textDecoration = if (a.textDecoration != b.textDecoration) b.textDecoration else it.textDecoration,
                    textCase = if (a.textCase != b.textCase) b.textCase else it.textCase,
                )
            }
            Did.CORNERS -> put { it.copy(cornerRadius = b.cornerRadius, cornerRadii = b.cornerRadii, cornerSmoothing = b.cornerSmoothing) }
            Did.OPACITY -> put { it.copy(opacity = b.opacity) }
            Did.SOLID -> put { it.copy(tiltX = b.tiltX, tiltY = b.tiltY, camera = b.camera, depth = b.depth, bevel = b.bevel, gloss = b.gloss, depthShade = b.depthShade, depthColor = b.depthColor, lightDir = b.lightDir) }
            Did.LAYOUT -> if (n.type == NodeType.FRAME) put { it.copy(layout = b.layout) }
            Did.MOTION -> if (n.parentId != null && b.parentId != null) put { it.copy(motion = b.motion, trim = b.trim) }
            Did.PROTOTYPE -> put { it.copy(interactions = b.interactions, reaction = b.reaction, scrollFixed = b.scrollFixed, scrollSticky = b.scrollSticky, overflow = if (it.type == NodeType.FRAME) b.overflow else it.overflow) }
            Did.VISIBLE -> put { it.copy(visible = b.visible) }
            Did.LOCK -> put { it.copy(locked = b.locked) }
            Did.SHAPE -> if (n.type == b.type) put { it.copy(sides = b.sides, innerRatio = b.innerRatio, arcStart = b.arcStart, arcSweep = b.arcSweep, arcRatio = b.arcRatio) }
            Did.MOVE -> list = list.translateSubtrees(listOf(id), b.x - a.x, b.y - a.y)
            Did.SIZE -> {
                val w = if (differ(a.w, b.w)) b.w else n.w
                val h = if (differ(a.h, b.h)) b.h else n.h
                if (n.libKey != null && n.type == NodeType.FRAME) list = list.stretchComponent(n, Rect(n.x, n.y, n.x + w, n.y + h), ::fitTexts)
                else if (n.type != NodeType.GROUP) {
                    val nn = n.withSize(w, h).let { if (it.type == NodeType.TEXT && w != n.w) it.copy(autoWidth = false) else it }
                    put { nn }
                    if (n.type == NodeType.FRAME && n.rotation == 0f && n.layout == null) list = list.applyConstraints(n, nn)
                }
            }
            Did.ROTATE -> list = list.rotateBy(id, b.rotation - a.rotation)
            else -> Unit
        }
    }
    if (list == nodes) { toast(tr("This doesn’t suit the picked layer", "К этому слою такое действие не подходит")); return }
    commit(list)
    Haptics.play(Haptic.CONFIRM)
    toast(tr("Repeated: ${step.did.en.lowercase()}", "Повторено: ${step.did.ru.lowercase()}"))
}

private fun List<Node>.rotateBy(id: String, deg: Float): List<Node> {
    val n = first { it.id == id }
    return rotateSubtree(descendantIds(id) + id, Offset(n.x + n.w / 2f, n.y + n.h / 2f), deg)
}

// ------------------------------------------------------------------ the list

/** Everything done since the file was opened, newest first: a tap goes back (or forward again) to that moment. */
@Composable
internal fun StepsSheet(state: EditorState, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (all, at) = remember(state.document, state.canUndo, state.canRedo) { state.historyDocs() }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        val colors = MaterialTheme.colorScheme // (those of the sheet)
        app.maket.ui.components.SheetTitle(tr("Actions", "Действия"), line = tr("Tap a moment to go back to it. Nothing is lost until you change something there.", "Нажмите на момент, чтобы вернуться к нему. Ничего не пропадёт, пока вы там что-нибудь не измените."))
        val list = rememberLazyListState((all.lastIndex - at - 2).coerceAtLeast(0))
        LazyColumn(state = list, modifier = Modifier.weight(1f, fill = false).sheetWindow(list), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(all.size, key = { all.lastIndex - it }) { row ->
                val i = all.lastIndex - row
                val step = remember(all[i]) { if (i == 0) null else stepBetween(all[i - 1], all[i]) }
                val here = i == at
                val later = i > at
                val bg by animateColorAsState(if (here) colors.secondaryContainer else colors.surfaceBright, Motion.effects(), label = "step")
                val fade = if (later) 0.5f else 1f
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = if (row == 0) 20.dp else 6.dp, topEnd = if (row == 0) 20.dp else 6.dp, bottomStart = if (i == 0) 20.dp else 6.dp, bottomEnd = if (i == 0) 20.dp else 6.dp))
                        .background(bg).clickable(enabled = !here) { Haptics.play(Haptic.TICK); state.goToStep(i) }.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(if (here) colors.primary else colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Icon(step?.did?.icon ?: Icons.Outlined.Description, null, Modifier.size(20.dp), tint = (if (here) colors.onPrimary else colors.onSurfaceVariant).copy(alpha = fade))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(step?.let { tr(it.did.en, it.did.ru) } ?: tr("File opened", "Файл открыт"), style = MaterialTheme.typography.titleSmall, color = (if (here) colors.onSecondaryContainer else colors.onSurface).copy(alpha = fade))
                        if (step != null && step.what.isNotBlank()) Text(step.what, style = MaterialTheme.typography.bodySmall, color = (if (here) colors.onSecondaryContainer else colors.onSurfaceVariant).copy(alpha = fade), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (here) Text(tr("Now", "Сейчас"), style = MaterialTheme.typography.labelLarge, color = colors.onSecondaryContainer, modifier = Modifier.padding(start = 12.dp))
                    else if (later) Text(tr("Undone", "Отменено"), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}
