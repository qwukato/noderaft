// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import app.maket.data.Repository
import app.maket.model.FillType
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.newId
import app.maket.platform.appDataDir
import app.maket.platform.ioDispatcher
import app.maket.platform.readTextFile
import app.maket.platform.strokeOutline
import app.maket.platform.unzip
import app.maket.platform.writeTextFile
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import app.maket.ui.components.LazyVerticalGrid
import app.maket.ui.components.RenameDialog
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Icons the user has brought in: kept as SVG in one file of the app, at hand in every design. */
internal object MyIcons {
    /** The pack's number beside those that come with the app (see [IconsTab]). */
    const val PACK = 9
    private const val MOST = 5000

    @Serializable
    class One(val id: String, val name: String, val svg: String)

    /** An icon ready to be shown: one shape of one colour, or [nodes] of several. */
    class Art(val path: Path?, val nodes: List<Node>)

    var list by mutableStateOf<List<One>>(emptyList()); private set
    private var read = false
    private val turn = Mutex()
    private val arts = HashMap<String, Art?>()
    private val path get() = appDataDir() + "/icons.json"

    suspend fun load() = turn.withLock {
        if (read) return@withLock
        val l = withContext(ioDispatcher) { runCatching { Repository.json.decodeFromString<List<One>>(readTextFile(path) ?: "[]") }.getOrDefault(emptyList()) }
        read = true; if (l.isNotEmpty()) list = l
    }

    private suspend fun change(f: (List<One>) -> List<One>) {
        load()
        turn.withLock {
            val now = f(list); list = now
            withContext(ioDispatcher) { writeTextFile(path, Repository.json.encodeToString(kotlinx.serialization.builtins.ListSerializer(One.serializer()), now)) }
        }
    }

    suspend fun rename(id: String, name: String) = change { l -> l.map { if (it.id == id) One(id, name.trim().ifEmpty { it.name }, it.svg) else it } }
    suspend fun delete(id: String) = change { l -> l.filter { it.id != id } }

    /** Takes SVG files, Android's vectors and archives of them. How many icons came; those that are here already don't come twice. */
    suspend fun add(files: List<Pair<String, ByteArray>>): Int {
        load()
        val made = withContext(Dispatchers.Default) {
            val had = list.mapTo(HashSet()) { it.svg }
            val all = files.flatMap { f -> if (f.second.size > 3 && f.second[0] == 'P'.code.toByte() && f.second[1] == 'K'.code.toByte()) unzip(f.second).filter { e -> "__MACOSX" !in e.first && (e.first.endsWith(".svg", true) || e.first.endsWith(".xml", true)) } else listOf(f) }
            all.take(MOST).mapNotNull { (file, bytes) ->
                val text = bytes.decodeToString().removePrefix("\uFEFF")
                val svg = when (xmlKind(text)) { XmlKind.SVG -> text; XmlKind.VECTOR -> vectorDrawableToSvg(text); else -> null }?.trim() ?: return@mapNotNull null
                if (svg.length > 400_000 || !had.add(svg) || artOf(svg) == null) return@mapNotNull null
                One(newId(), file.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').removePrefix("ic_").replace('_', ' ').replace('-', ' ').trim().ifEmpty { "Icon" }, svg)
            }
        }
        if (made.isNotEmpty()) change { (made + it).take(MOST) }
        return made.size
    }

    fun art(o: One): Art? = arts.getOrPut(o.id) { artOf(o.svg) }

    /** The SVG as an icon in the 24 × 24 box; null when there is nothing in it to see. */
    fun artOf(svg: String): Art? = runCatching {
        val r = importSvg(svg, "Icon") ?: return null
        if (r.width <= 0f || r.height <= 0f) return null
        val seen = r.nodes.filter { n -> n.visible && n.type != NodeType.GROUP && (n.type == NodeType.IMAGE || n.type == NodeType.TEXT || n.fills.any { it.visible } || n.strokes.any { it.visible && it.width > 0f }) }
        if (seen.isEmpty()) return null
        val paints = seen.flatMap { n -> n.fills.filter { it.visible } + n.strokes.filter { it.visible && it.width > 0f }.map { s -> s.paint ?: app.maket.model.Fill(s.color) } }
        val plain = seen.none { it.type == NodeType.IMAGE || it.type == NodeType.TEXT || it.effects.isNotEmpty() } && paints.all { it.type == FillType.SOLID } && paints.distinctBy { it.color }.size == 1
        Art(if (plain) shape(seen, r.width, r.height) else null, r.nodes)
    }.getOrNull()

    /** All that is painted as one outline, lines made into shapes. */
    fun shape(seen: List<Node>, w: Float, h: Float): Path? {
        var all = Path()
        fun put(p: Path) { all = Path().also { it.op(all, p, PathOperation.Union) } }
        for (n in seen) {
            if (n.type == NodeType.IMAGE || n.type == NodeType.TEXT) continue
            val o = n.outline().also { p -> n.ownTransform()?.let { p.transform(it) } }
            val open = n.type == NodeType.LINE || n.type == NodeType.PATH && !n.closed && n.segs.isEmpty()
            if (!open && n.fills.any { it.visible }) put(o)
            for (s in n.strokes) if (s.visible && s.width > 0f) {
                val aside = !open && s.align != 0
                val ring = strokeOutline(o, if (aside) s.width * 2f else s.width, s.effectiveCap(open), s.effectiveJoin(open)) ?: continue
                put(if (aside) Path().also { it.op(ring, o, if (s.align == 1) PathOperation.Intersect else PathOperation.Difference) } else ring)
            }
        }
        if (all.isEmpty) return null
        val k = 24f / maxOf(w, h)
        return all.also { it.transform(androidx.compose.ui.graphics.Matrix().apply { translate((24f - w * k) / 2f, (24f - h * k) / 2f); scale(k, k) }) }
    }

    fun has(name: String) = list.any { it.name == name }
}

/** Puts one of the user's icons into the design, or in the place of the picked one. */
private fun EditorState.placeMine(o: MyIcons.One, art: MyIcons.Art, swapping: Boolean) {
    val p = art.path ?: if (swapping) MyIcons.shape(art.nodes.filter { it.type != NodeType.GROUP && it.visible && it.type != NodeType.FRAME }, art.nodes.first().w, art.nodes.first().h) else null
    if (p != null) placeIcon(p, o.name) else importSvgText(o.svg, o.name)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MyIconsTab(state: EditorState, query: String, compact: Boolean, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    LaunchedEffect(Unit) { MyIcons.load() }
    val swapping = state.iconSwapTarget != null || state.selectedNodes.singleOrNull()?.let { it.type == NodeType.PATH && it.name.isIconLayer() } == true
    val shown = MyIcons.list.let { l -> if (query.isBlank()) l else l.filter { query.trim().lowercase() in it.name.lowercase() } }
    var renaming by remember { mutableStateOf<MyIcons.One?>(null) }
    fun take(files: List<Pair<String, ByteArray>>) {
        if (files.isEmpty()) return
        scope.launch {
            val n = MyIcons.add(files)
            Haptics.play(if (n > 0) Haptic.CONFIRM else Haptic.REJECT)
            state.toast(if (n > 0) tr("Icons added: $n", "Добавлено иконок: $n") else tr("No new icons in there: SVG or Android vectors are needed", "Новых иконок там нет: нужны SVG или векторы Android"))
        }
    }
    LazyVerticalGrid(
        state = rememberLazyGridState(), columns = GridCells.Adaptive(64.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { scope.launch { take(app.maket.platform.pickAnyFiles(listOf("*/*"))) } }) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Files", "Файлы"))
                    }
                    OutlinedButton(onClick = { take(listOf("Icon.svg" to clip.getText()?.text.orEmpty().encodeToByteArray())) }) {
                        Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Paste SVG", "Вставить SVG"))
                    }
                    if (state.selection.isNotEmpty() && state.iconSwapTarget == null) OutlinedButton(onClick = {
                        val roots = state.selectedNodes.filter { n -> n.parentId == null || n.parentId !in state.selection }
                        val name = roots.firstOrNull()?.name.orEmpty().removePrefix("Icon / ").replace('/', ' ').replace('.', ' ')
                        renderSvg(roots, state.document, state.nodes, curves = true)?.let { take(listOf("$name.svg" to it)) }
                    }) {
                        Icon(Icons.Outlined.SelectAll, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("From selection", "Из выделенного"))
                    }
                }
                if (MyIcons.list.isEmpty()) Text(
                    tr("Your own icons, in every project: SVG files, Android vectors (XML) or a .zip with them.", "Ваши иконки, доступные во всех проектах: файлы SVG, векторы Android (XML) или .zip с ними."),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                ) else Text(
                    if (swapping) tr("Tap an icon to replace the selected one", "Нажмите на иконку, чтобы заменить выбранную") else if (shown.isEmpty()) tr("Nothing found", "Ничего не найдено") else tr("Hold an icon to rename or delete it", "Удерживайте иконку, чтобы переименовать или удалить"),
                    style = MaterialTheme.typography.labelLarge, color = if (swapping) colors.primary else colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
        items(shown.size, key = { "my-" + shown[it].id }) { i ->
            val o = shown[i]
            val art = remember(o.id) { MyIcons.art(o) } ?: return@items
            var menu by remember { mutableStateOf(false) }
            Box {
                MineTile(o, art, measurer, onHold = { menu = true; Haptics.play(Haptic.LONG_PRESS) }) {
                    state.placeMine(o, art, swapping)
                    if (compact && !swapping) onClose()
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(tr("Rename", "Переименовать")) }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; renaming = o })
                    DropdownMenuItem(text = { Text(tr("Delete", "Удалить")) }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; scope.launch { MyIcons.delete(o.id) } })
                }
            }
        }
    }
    renaming?.let { o -> RenameDialog(tr("Rename icon", "Переименовать иконку"), o.name, onConfirm = { n -> renaming = null; scope.launch { MyIcons.rename(o.id, n) } }, onDismiss = { renaming = null }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MineTile(o: MyIcons.One, art: MyIcons.Art, measurer: androidx.compose.ui.text.TextMeasurer, onHold: () -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    Column(
        Modifier.clip(if (e) RoundedCornerShape(16.dp) else MaterialTheme.shapes.medium).background(if (e) colors.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onLongClick = onHold) { Haptics.play(Haptic.CLICK); onClick() }.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val tint = colors.onSurface
        if (art.path != null) Canvas(Modifier.size(30.dp)) { val k = size.width / 24f; scale(k, k, Offset.Zero) { drawPath(art.path, tint) } }
        else ComponentPreview(art.nodes, measurer, Modifier.size(30.dp), maxScale = 8f, room = 0.dp)
        Spacer(Modifier.height(4.dp))
        TileLabel(o.name)
    }
}
