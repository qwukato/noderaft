// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.BorderOuter
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Css
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Flip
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.model.BoolOp
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.LocalSheetClose
import app.maket.ui.components.fadingEdges
import app.maket.ui.components.verticalScroll
import app.maket.ui.icons.MaketIcons
import app.maket.ui.tr
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/*
 * Everything that can be done right now, one tap from the bottom bar's "⋯": large buttons with their names, the everyday
 * ones first. With a layer selected they are what can be done to it, otherwise the tools and the file.
 */

internal class BarAct(val label: String, val icon: ImageVector, val danger: Boolean = false, val on: Boolean = false, val run: () -> Unit)
internal class ActGroup(val title: String, val acts: List<BarAct>)

private fun act(en: String, ru: String, icon: ImageVector, danger: Boolean = false, on: Boolean = false, run: () -> Unit) = BarAct(tr(en, ru), icon, danger, on, run)

/** A button of the bar as an action here, if it can be used now. */
private fun List<BarButton>.of(id: String, s: EditorState, a: BarActions, danger: Boolean = false): BarAct? =
    firstOrNull { it.id == id }?.takeIf { it.enabled(s) }?.let { b -> BarAct(b.label(), b.icon(s), danger, b.selected(s)) { b.run(s, a) } }

/** What can be done to [sel]. */
internal fun selectionActs(s: EditorState, sel: List<Node>, a: BarActions): List<ActGroup> {
    val one = sel.singleOrNull()
    fun b(id: String, danger: Boolean = false) = SelectionBarButtons.of(id, s, a, danger)
    fun dock(section: Section): BarAct? = if (section !in sectionsFor(sel)) null else BarAct(section.title(one), section.icon()) { s.openDock(section) }
    val drawn = sel.any { it.type != NodeType.GROUP && it.type != NodeType.IMAGE }
    val holds = sel.any { n -> n.type == NodeType.GROUP || n.type == NodeType.FRAME && s.nodes.any { it.parentId == n.id } }
    val contours = one != null && one.libKey == null && one.type == NodeType.PATH && one.segs.isNotEmpty() && one.segs.contours().size > 1
    val pointed = setOf(NodeType.PATH, NodeType.LINE, NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR)
    return listOf(
        ActGroup(tr("Edit", "Правка"), listOfNotNull(
            b("copy"), b("paste"), b("duplicate"), b("delete", danger = true), b("cut"), b("hide"), b("lock"), b("rename"), b("multi"),
            if (one != null) act("Select alike", "Выделить похожие", Icons.Outlined.AutoAwesomeMotion) { s.selectMatching() } else null,
            if (s.canRepeat()) b("repeat") else null,
        )),
        ActGroup(tr("Look", "Вид"), listOfNotNull(
            if (one != null && one.type == NodeType.PATH && one.name.isIconLayer()) act("Replace icon", "Заменить иконку", MaketIcons.Icons) { s.iconSwapTarget = one.id; s.iconSheetFor = one.id } else null,
            b(BAR_COLOR), dock(Section.COMPONENT), dock(Section.TEXT), dock(Section.IMAGE), dock(Section.STROKE), dock(Section.CORNERS), dock(Section.EFFECTS), dock(Section.OPACITY),
            dock(Section.DISTORT), dock(Section.COLORS), b("styles"), b("copystyle"), b("pastestyle"),
            if (one != null && s.canTakeImageFill(one)) act("Fill with photo", "Заливка фото", MaketIcons.Image) { s.requestImageFill(one.id) } else null,
            if (drawn) act("Swap fill and stroke", "Заливка вместо обводки", Icons.Outlined.SwapHoriz) { s.swapFillAndStroke() } else null,
        )),
        ActGroup(tr("Place", "Расположение"), listOfNotNull(
            dock(Section.LAYOUT), dock(Section.ARRANGE), b("front"), b("forward"), b("backward"), b("back"), b("centerh"), b("centerv"), if (one != null) b("rotate") else null, b("flip"),
            if (sel.any { it.parentId != null }) act("Move out of frame", "Вынести из фрейма", Icons.Outlined.Logout) { s.moveOutOfParent() } else null,
            if (sel.isNotEmpty() && sel.all { it.parentId != null }) act("Fixed size in group", "Размер не меняется", Icons.Outlined.PhotoSizeSelectSmall, on = sel.all { it.fixedSize }) { s.toggleFixedSize() } else null,
        )),
        ActGroup(tr("Structure", "Структура"), listOfNotNull(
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
        ActGroup(tr("Use", "Дальше"), listOfNotNull(
            b("export"), b("prototype"), b("play"),
            act("To my icons", "В мои иконки", Icons.Outlined.LibraryAdd) { MainScope().launch { s.selectionToMyIcons() } },
            act("Plugins", "Плагины", Icons.Outlined.Extension) { s.plugins.show() },
            if (s.devMode && one != null) act("Copy Compose", "Код Compose", Icons.Outlined.Code) { a.copyText(s.composeFor(one.id)); s.toast(tr("Jetpack Compose copied", "Код Jetpack Compose скопирован")) } else null,
            if (s.devMode && one != null) act("Copy XML", "Код XML", Icons.Outlined.DataObject) { a.copyText(s.xmlLayoutFor(one.id)); s.toast(tr("Android XML copied", "Android XML скопирован")) } else null,
            if (s.devMode && one != null) act("Copy CSS", "Код CSS", Icons.Outlined.Css) { a.copyText(one.cssSnippet()); s.toast(tr("CSS copied", "CSS скопирован")) } else null,
        )),
    )
}

/** What can be done with nothing selected: the tools, what to add, the canvas and the file. */
internal fun canvasActs(s: EditorState, a: BarActions): List<ActGroup> {
    fun b(id: String) = ToolBarButtons.of(id, s, a)
    return listOf(
        ActGroup(tr("Tools", "Инструменты"), listOfNotNull(
            b(BAR_CURSOR), b("hand"), b("frame"), b("text"), b("rect"), b("ellipse"), b("line"), b("arrow"), b("polygon"), b("star"), b("pen"), b("pencil"),
        )),
        ActGroup(tr("Add", "Добавить"), listOfNotNull(
            b("components"),
            act("Icons", "Иконки", MaketIcons.Icons) { s.libraryTab = 2; s.libraryOpen = true; s.dockOpen = false },
            b("image"), act("Video", "Видео", Icons.Outlined.Movie) { s.pickVideo?.invoke(null) }, b("paste"),
        )),
        ActGroup(tr("Canvas", "Холст"), listOfNotNull(
            b("layers"), b("fit"), b("multi"), act("Select all", "Выделить всё", Icons.Outlined.SelectAll) { s.selectAll() }, b("play"), b("prototype"), b("undo"), b("redo"),
            if (s.nodes.any { !it.visible }) act("Show hidden layers", "Показать скрытые", Icons.Outlined.Visibility) { s.showAllLayers() } else null,
            if (s.nodes.any { it.locked }) act("Unlock all", "Открепить всё", Icons.Outlined.LockOpen) { s.unlockAllLayers() } else null,
        )),
        ActGroup(tr("File", "Файл"), listOfNotNull(
            b("colors"), act("Plugins", "Плагины", Icons.Outlined.Extension) { s.plugins.show() }, b("variations"), b("replace"), b("steps"), b("versions"), b("find"), b("dev"),
        )),
    )
}

@Composable
internal fun AllActionsSheet(state: EditorState, actions: BarActions, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // What it was opened for: it stays while the sheet slides away, even if the layer is gone (Delete)
    val picked = remember { state.selectedNodes.isNotEmpty() }
    val groups = remember { (if (picked) selectionActs(state, state.selectedNodes, actions) else canvasActs(state, actions)).filter { it.acts.isNotEmpty() } }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.62f) {
        val close = LocalSheetClose.current
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (picked) tr("All actions", "Все действия") else tr("All tools", "Все инструменты"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = { Haptics.play(Haptic.CLICK); close(); state.barSetupOpen = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 16.dp)) {
                Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Set up the bar", "Настроить"))
            }
        }
        val scroll = rememberScrollState()
        val above by androidx.compose.animation.core.animateDpAsState(if (scroll.canScrollBackward) 20.dp else 0.dp, Motion.effects(), label = "above")
        Column(Modifier.weight(1f, fill = false).fadingEdges(horizontal = false, start = above, end = 0.dp).verticalScroll(scroll).padding(bottom = 24.dp)) {
            // One grid for all the groups, so the columns stand in line
            LabelledGrid(groups.flatMap { g -> g.acts.map { it.label } }) { cols, w, style ->
                groups.forEach { g ->
                    Text(g.title, style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp))
                    g.acts.chunked(cols).forEach { line ->
                        Row { line.forEach { b -> ActTile(b, style, Modifier.width(w)) { Haptics.play(if (b.danger) Haptic.CONFIRM else Haptic.CLICK); close(); b.run() } } }
                    }
                }
            }
        }
    }
}

/** A tonal button with its name under it. */
@Composable
private fun ActTile(b: BarAct, label: TextStyle, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val r by androidx.compose.animation.core.animateDpAsState(if (e && (pressed || b.on)) 24.dp else if (e) 18.dp else 14.dp, Motion.fastSpatial(), label = "act")
    val k by androidx.compose.animation.core.animateFloatAsState(if (e && pressed) 0.94f else 1f, Motion.fastSpatial(), label = "actk")
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = onClick).padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.scale(k).size(width = 56.dp, height = 48.dp).clip(RoundedCornerShape(r)).background(if (b.danger) colors.errorContainer else if (b.on) colors.primary else colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) { Icon(b.icon, null, Modifier.size(24.dp), tint = if (b.danger) colors.onErrorContainer else if (b.on) colors.onPrimary else colors.onSurface) }
        Text(b.label, style = label, color = colors.onSurface, textAlign = TextAlign.Center, minLines = 2, maxLines = 3, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * Columns wide enough for the longest word of [labels], all in one size of type: a name is never cut or broken in the
 * middle of a word. [content] gets the number of columns, their width and the style of the names.
 */
@Composable
internal fun LabelledGrid(labels: List<String>, modifier: Modifier = Modifier, content: @Composable (cols: Int, width: Dp, label: TextStyle) -> Unit) {
    val measurer = rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    val base = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, lineHeight = 15.sp, fontSize = 11.5.sp)
    val word = remember(labels, base, density) { with(density) { (labels.flatMap { it.split(' ') }.distinct().maxOfOrNull { measurer.measure(it, base, softWrap = false).size.width } ?: 0).toDp() + 1.dp } }
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        // Four in a row on a phone: for that the type may lose a tenth of its size
        val inner = 4.dp
        val cols = (maxWidth / (word * 0.88f + inner)).toInt().coerceIn(2, 8).let { c -> minOf(c, (maxWidth / 72.dp).toInt().coerceAtLeast(2)) }
        val w = maxWidth / cols
        val k = ((w - inner) / word).coerceAtMost(1f)
        Column { content(cols, w, if (k < 1f) base.copy(fontSize = base.fontSize * k) else base) }
    }
}
