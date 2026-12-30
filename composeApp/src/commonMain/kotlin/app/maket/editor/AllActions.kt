// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.BorderOuter
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Css
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoSizeSelectSmall
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.model.BoolOp
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.displayName
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.Cell
import app.maket.ui.components.CellGrid
import app.maket.ui.components.CellTone
import app.maket.ui.components.HeroCells
import app.maket.ui.components.LocalSheetClose
import app.maket.ui.components.ShapeAvatar
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.UiShapes
import app.maket.ui.components.fadingEdges
import app.maket.ui.components.verticalScroll
import app.maket.ui.icons.MaketIcons
import app.maket.ui.tr
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/*
 * Everything that can be done right now, on one sheet: the four things done most in a row on top, the rest in cards by what
 * they are about. With layers selected it is what can be done to them (the bar's "⋯", or a finger held on them); with nothing
 * selected, what can be added and done to the page and the file (a finger held on the empty canvas).
 */

internal class ActGroup(val title: String, val tone: CellTone, val acts: List<Cell>)
internal class Acts(val hero: List<Cell>, val groups: List<ActGroup>) { val all get() = hero + groups.flatMap { it.acts } }

private fun act(en: String, ru: String, icon: ImageVector, danger: Boolean = false, on: Boolean = false, run: () -> Unit) = Cell(icon, tr(en, ru), danger, on, run)

/** A button of the bar as an action here, if it can be used now. */
private fun List<BarButton>.of(id: String, s: EditorState, a: BarActions, danger: Boolean = false): Cell? =
    firstOrNull { it.id == id }?.takeIf { it.enabled(s) }?.let { b -> Cell(b.icon(s), b.label(), danger, b.selected(s)) { b.run(s, a) } }

/** What can be done to [sel]. */
internal fun selectionActs(s: EditorState, sel: List<Node>, a: BarActions): Acts {
    val one = sel.singleOrNull()
    fun b(id: String, danger: Boolean = false) = SelectionBarButtons.of(id, s, a, danger)
    fun dock(section: Section): Cell? = if (section !in sectionsFor(sel)) null else Cell(section.icon(), section.title(one)) { s.openDock(section) }
    val drawn = sel.any { it.type != NodeType.GROUP && it.type != NodeType.IMAGE }
    val holds = sel.any { n -> n.type == NodeType.GROUP || n.type == NodeType.FRAME && s.nodes.any { it.parentId == n.id } }
    val contours = one != null && one.libKey == null && one.type == NodeType.PATH && one.segs.isNotEmpty() && one.segs.contours().size > 1
    val pointed = setOf(NodeType.PATH, NodeType.LINE, NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR)
    return Acts(listOfNotNull(b("copy"), b("paste"), b("duplicate"), b("delete", danger = true)), listOf(
        ActGroup(tr("Look", "Вид"), CellTone.SECONDARY, listOfNotNull(
            if (one != null && one.type == NodeType.TEXT) act("Edit text", "Изменить текст", MaketIcons.Pencil) { s.startTextEditing(one.id) } else null,
            if (one != null && one.type == NodeType.PATH && one.name.isIconLayer()) act("Replace icon", "Заменить иконку", MaketIcons.Icons) { s.iconSwapTarget = one.id; s.iconSheetFor = one.id } else null,
            dock(Section.COMPONENT), dock(Section.TEXT), dock(Section.IMAGE), dock(Section.FILL), dock(Section.STROKE), dock(Section.CORNERS), dock(Section.EFFECTS), dock(Section.OPACITY),
            dock(Section.DISTORT), dock(Section.COLORS), b("styles"), b("copystyle"), b("pastestyle"),
            if (one != null && s.canTakeImageFill(one)) act("Fill with photo", "Заливка фото", MaketIcons.Image) { s.requestImageFill(one.id) } else null,
            if (drawn) act("Swap fill and stroke", "Заливка вместо обводки", Icons.Outlined.SwapHoriz) { s.swapFillAndStroke() } else null,
        )),
        ActGroup(tr("Edit", "Правка"), CellTone.PRIMARY, listOfNotNull(
            b("hide"), b("lock"), b("rename"), b("cut"), b("multi"),
            if (one != null) act("Select alike", "Выделить похожие", Icons.Outlined.AutoAwesomeMotion) { s.selectMatching() } else null,
            if (s.canRepeat()) b("repeat") else null,
        )),
        ActGroup(tr("Place", "Расположение"), CellTone.TERTIARY, listOfNotNull(
            dock(Section.LAYOUT), dock(Section.ARRANGE), b("front"), b("back"), b("forward"), b("backward"), b("centerh"), b("centerv"), if (one != null) b("rotate") else null, b("flip"),
            if (sel.any { it.parentId != null }) act("Move out of frame", "Вынести из фрейма", Icons.Outlined.Logout) { s.moveOutOfParent() } else null,
            if (sel.isNotEmpty() && sel.all { it.parentId != null }) act("Fixed size in group", "Размер не меняется", Icons.Outlined.PhotoSizeSelectSmall, on = sel.all { it.fixedSize }) { s.toggleFixedSize() } else null,
        )),
        ActGroup(tr("Structure", "Структура"), CellTone.SECONDARY, listOfNotNull(
            b("group"), if (holds) b("ungroup") else null,
            if (one?.layout == null || one.layout.direction == LayoutDirection.NONE) b("autolayout") else dock(Section.AUTO_LAYOUT),
            b("wrap"), b("component"),
            one?.let { n -> if (n.liveOf.isNullOrEmpty()) act("Live copy", "Живая копия", MaketIcons.Frame) { s.addLiveCopy() } else act("Go to the original", "К оригиналу", MaketIcons.Frame) { s.showLiveSource(n) } },
            act("Make scrollable", "Сделать с прокруткой", Icons.Outlined.SwapVert) { s.makeScrollable() },
            b("mask"),
            if (drawn || sel.any { it.isContainer }) b("flatten") else null,
            if (one != null && contours) act("Split contours", "Разделить контуры", Icons.Outlined.CallSplit) { s.splitContours() }
            else if (one != null && one.libKey == null && one.type in pointed) act("Edit points", "Точки контура", MaketIcons.Vector) { s.startPointEditing(one.id) } else null,
            if (sel.any { n -> n.strokes.any { it.visible && it.width > 0f } }) act("Outline stroke", "Обводку в контур", Icons.Outlined.BorderOuter) { s.outlineStroke() } else null,
            if (sel.any { it.type == NodeType.TEXT }) act("Text to vector", "Текст в вектор", Icons.Outlined.TextFields) { s.textToVector() } else null,
        ) + if (sel.size < 2) emptyList() else listOf(
            act("Union", "Объединить", MaketIcons.BoolUnion) { s.booleanOp(BoolOp.UNION) },
            act("Subtract", "Вычесть", MaketIcons.BoolSubtract) { s.booleanOp(BoolOp.SUBTRACT) },
            act("Intersect", "Пересечь", MaketIcons.BoolIntersect) { s.booleanOp(BoolOp.INTERSECT) },
            act("Exclude", "Исключить", MaketIcons.BoolExclude) { s.booleanOp(BoolOp.EXCLUDE) },
        )),
        ActGroup(tr("Then", "Дальше"), CellTone.PRIMARY, listOfNotNull(
            b("export"), b("prototype"), b("play"),
            act("To my icons", "В мои иконки", Icons.Outlined.LibraryAdd) { MainScope().launch { s.selectionToMyIcons() } },
            act("Plugins", "Плагины", Icons.Outlined.Extension) { s.plugins.show() },
            if (s.devMode && one != null) act("Copy Compose", "Код Compose", Icons.Outlined.Code) { a.copyText(s.composeFor(one.id)); s.toast(tr("Jetpack Compose copied", "Код Jetpack Compose скопирован")) } else null,
            if (s.devMode && one != null) act("Copy XML", "Код XML", Icons.Outlined.DataObject) { a.copyText(s.xmlLayoutFor(one.id)); s.toast(tr("Android XML copied", "Android XML скопирован")) } else null,
            if (s.devMode && one != null) act("Copy CSS", "Код CSS", Icons.Outlined.Css) { a.copyText(one.cssSnippet()); s.toast(tr("CSS copied", "CSS скопирован")) } else null,
        )),
    ).filter { it.acts.isNotEmpty() })
}

/** What can be done with nothing selected; [at] is the place on the canvas it was asked for at. */
internal fun canvasActs(s: EditorState, a: BarActions, at: androidx.compose.ui.geometry.Offset? = null): Acts {
    fun b(id: String) = ToolBarButtons.of(id, s, a)
    return Acts(listOfNotNull(
        if (at != null) act("Paste here", "Вставить сюда", Icons.Outlined.ContentPaste) { s.pasteAt(at) } else b("paste"),
        act("Select all", "Выделить всё", Icons.Outlined.SelectAll) { s.selectAll() }, b("fit"), b("play"),
    ), listOf(
        ActGroup(tr("Add", "Добавить"), CellTone.SECONDARY, listOfNotNull(
            b("components"), act("Icons", "Иконки", MaketIcons.Icons) { s.libraryTab = 2; s.libraryOpen = true; s.dockOpen = false },
            act("Shapes", "Фигуры", MaketIcons.Star) { s.libraryTab = 1; s.libraryOpen = true; s.dockOpen = false },
            b("image"), act("Video", "Видео", Icons.Outlined.Movie) { s.pickVideo?.invoke(null) }, b("text"), b("frame"), b("pencil"),
        )),
        ActGroup(tr("Canvas", "Холст"), CellTone.TERTIARY, listOfNotNull(
            b("layers"), b("hand"), b("multi"), b("prototype"), b("undo"), b("redo"),
            if (s.nodes.any { !it.visible }) act("Show hidden layers", "Показать скрытые", Icons.Outlined.Visibility) { s.showAllLayers() } else null,
            if (s.nodes.any { it.locked }) act("Unlock all", "Открепить всё", Icons.Outlined.LockOpen) { s.unlockAllLayers() } else null,
        )),
        ActGroup(tr("File", "Файл"), CellTone.PRIMARY, listOfNotNull(
            b("colors"), act("Plugins", "Плагины", Icons.Outlined.Extension) { s.plugins.show() }, b("variations"), b("replace"), b("steps"), b("versions"), b("find"), b("dev"),
        )),
    ).filter { it.acts.isNotEmpty() })
}

@Composable
internal fun AllActionsSheet(state: EditorState, actions: BarActions, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    // What it was opened for: it stays while the sheet slides away, even if the layer is gone (Delete)
    val sel = remember { state.selectedNodes }
    val acts = remember { if (sel.isNotEmpty()) selectionActs(state, sel, actions) else canvasActs(state, actions, state.allActionsAt) }
    val size = remember { state.selectionBounds }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.68f) {
        val close = LocalSheetClose.current
        fun closing(c: Cell) = Cell(c.icon, c.label, c.danger, c.on) { close(); c.onClick() }
        // What it is all about, and the way to the bar's own buttons
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            val icon = if (sel.size > 1) MaketIcons.Group else sel.singleOrNull()?.icon() ?: MaketIcons.Layers
            if (e) ShapeAvatar(UiShapes.Cookie9, colors.primaryContainer, false, size = 48.dp) { Icon(icon, null, Modifier.size(24.dp), tint = colors.onPrimaryContainer) }
            else Icon(icon, null, Modifier.padding(horizontal = 8.dp).size(24.dp), tint = colors.onSurfaceVariant)
            Column(Modifier.weight(1f).padding(horizontal = if (e) 14.dp else 12.dp)) {
                app.maket.ui.components.FitText(
                    when (sel.size) { 0 -> state.page.name; 1 -> sel[0].name; else -> tr("${sel.size} layers", "Слоёв: ${sel.size}") },
                    MaterialTheme.typography.titleLarge, colors.onSurface, minSize = 16.sp,
                )
                val what = if (sel.isEmpty()) tr("The canvas", "Холст") else if (sel.size == 1) sel[0].type.displayName() else tr("Mixed", "Разные")
                Text(what + (size?.let { b -> " · ${fmt(sel.singleOrNull()?.w ?: b.width)} × ${fmt(sel.singleOrNull()?.h ?: b.height)}" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
            }
            val setUp = tr("Set up the bottom bar", "Настроить нижнюю панель"); val open = { Haptics.play(Haptic.CLICK); close(); state.barSetupOpen = true }
            if (e) app.maket.ui.components.Tip(setUp) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(colors.secondaryContainer).clickable(onClick = open), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Tune, setUp, Modifier.size(24.dp), tint = colors.onSecondaryContainer) }
            } else TipIconButton(Icons.Outlined.Tune, setUp, open)
        }
        val scroll = rememberScrollState()
        val above by androidx.compose.animation.core.animateDpAsState(if (scroll.canScrollBackward) 20.dp else 0.dp, Motion.effects(), label = "above")
        Column(Modifier.weight(1f, fill = false).fadingEdges(horizontal = false, start = above, end = 0.dp).verticalScroll(scroll).padding(bottom = 24.dp)) {
            HeroCells(acts.hero.map(::closing), Modifier.padding(horizontal = if (e) 16.dp else 8.dp))
            val words = remember(acts) { acts.groups.flatMap { g -> g.acts.map { it.label } } }
            acts.groups.forEach { g ->
                if (!e) HorizontalDivider(Modifier.padding(top = 8.dp), color = colors.outlineVariant)
                Text(g.title, style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.padding(start = if (e) 24.dp else 16.dp, end = 16.dp, top = if (e) 18.dp else 14.dp, bottom = if (e) 8.dp else 4.dp))
                CellGrid(g.acts.map(::closing), Modifier.padding(horizontal = if (e) 16.dp else 8.dp), g.tone, words)
            }
        }
    }
}
