// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.UploadFile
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
import app.maket.ui.components.sheetWindow
import app.maket.data.Repository
import app.maket.model.FillType
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.center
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

    /** An icon ready to be shown: one shape of one colour, or [nodes] of several (with the [images] in them). */
    class Art(val path: Path?, val nodes: List<Node>, val images: Map<String, String> = emptyMap())

    /** What came of adding: the new ones, those that were here already, and how many files were no icons. */
    class Added(val new: List<String>, val same: List<String>, val bad: Int)

    /** Just added (or found to be here already): shown marked for a while. */
    var fresh by mutableStateOf<Set<String>>(emptySet())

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

    /** Seen through to the end: what asked for it may be gone as soon as the list changes (a deleted icon, the first "Add"). */
    private suspend fun change(f: (List<One>) -> List<One>) = withContext(kotlinx.coroutines.NonCancellable) {
        load()
        turn.withLock {
            val now = f(list); list = now
            withContext(ioDispatcher) { writeTextFile(path, Repository.json.encodeToString(kotlinx.serialization.builtins.ListSerializer(One.serializer()), now)) }
        }
    }

    suspend fun rename(id: String, name: String) = change { l -> l.map { if (it.id == id) One(id, name.trim().ifEmpty { it.name }, it.svg) else it } }
    suspend fun delete(id: String) = change { l -> l.filter { it.id != id } }

    /**
     * Takes SVG files, Android's vectors, pictures (PNG, JPG, WebP), archives of them, and any text with SVG code in it (a web
     * page, a React component, an answer of an AI). Those that are here already don't come twice.
     */
    suspend fun add(files: List<Pair<String, ByteArray>>): Added {
        load()
        val made = ArrayList<One>(); val same = LinkedHashSet<String>(); var bad = 0
        withContext(Dispatchers.Default) {
            val had = HashMap<String, String>(); list.forEach { had[it.svg] = it.id }
            fun put(file: String, svg: String?): Boolean {
                val text = svg?.trim() ?: return false
                had[text]?.let { same += it; return true }
                if (artOf(text) == null) return false
                val name = file.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').removePrefix("ic_").replace('_', ' ').replace('-', ' ').trim().ifEmpty { "Icon" }
                val o = One(newId(), name, text); had[text] = o.id; made += o
                return true
            }
            for (f in files) {
                val zip = f.second.size > 3 && f.second[0] == 'P'.code.toByte() && f.second[1] == 'K'.code.toByte()
                val inside = if (!zip) listOf(f) else unzip(f.second).filter { e -> "__MACOSX" !in e.first && e.first.substringAfterLast('.').lowercase() in Inside }
                if (inside.isEmpty()) bad++
                for ((name, bytes) in inside) {
                    if (made.size >= MOST) break
                    if (isPicture(bytes)) { if (!put(name, pictureSvg(bytes))) bad++; continue }
                    val text = if (bytes.size > 4_000_000) "" else bytes.decodeToString().removePrefix("\uFEFF")
                    val found = svgsIn(text).filter { it.length <= 400_000 }
                    var ok = false
                    found.forEachIndexed { i, svg -> if (put(if (found.size > 1) name.substringBeforeLast('.') + " ${i + 1}.svg" else name, svg)) ok = true }
                    if (!ok) bad++
                }
            }
        }
        if (made.isNotEmpty()) change { (made + it).take(MOST) }
        val out = Added(made.map { it.id }, same.toList(), bad)
        fresh = (out.new.ifEmpty { out.same }).toSet()
        return out
    }

    private val Inside = setOf("svg", "xml", "png", "jpg", "jpeg", "webp")

    /** PNG, JPEG, WebP or GIF, by the first bytes. */
    private fun isPicture(b: ByteArray): Boolean {
        fun at(i: Int, vararg v: Int) = b.size > i + v.size && v.indices.all { b[i + it] == v[it].toByte() }
        return at(0, 0x89, 0x50, 0x4E, 0x47) || at(0, 0xFF, 0xD8, 0xFF) || at(0, 0x47, 0x49, 0x46, 0x38) || at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50)
    }

    /** A picture as an icon: no larger than it needs to be, 48 across on the canvas. */
    private fun pictureSvg(bytes: ByteArray): String? = runCatching {
        var img = app.maket.platform.decodeImage(bytes) ?: return null
        if (img.width < 1 || img.height < 1) return null
        // (by halves: one big step would leave thin lines torn)
        while (maxOf(img.width, img.height) > 384) {
            val k = maxOf(0.5f, 384f / maxOf(img.width, img.height))
            img = resized(img, (img.width * k).toInt().coerceAtLeast(1), (img.height * k).toInt().coerceAtLeast(1))
        }
        val k = 48f / maxOf(img.width, img.height); val w = img.width * k; val h = img.height * k
        val data = kotlin.io.encoding.Base64.Default.encode(app.maket.platform.encodePng(img))
        """<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="$w" height="$h" viewBox="0 0 $w $h"><image width="$w" height="$h" xlink:href="data:image/png;base64,$data"/></svg>"""
    }.getOrNull()

    private fun resized(img: androidx.compose.ui.graphics.ImageBitmap, w: Int, h: Int): androidx.compose.ui.graphics.ImageBitmap {
        val out = androidx.compose.ui.graphics.ImageBitmap(w, h)
        androidx.compose.ui.graphics.Canvas(out).drawImageRect(
            img, srcSize = androidx.compose.ui.unit.IntSize(img.width, img.height), dstSize = androidx.compose.ui.unit.IntSize(w, h),
            paint = androidx.compose.ui.graphics.Paint().apply { filterQuality = androidx.compose.ui.graphics.FilterQuality.High; isAntiAlias = true },
        )
        return out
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
        Art(if (plain) shape(seen, r.width, r.height) else null, r.nodes, r.images)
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

/** A picture in the place of the picked icon: its middle, the same largest side. */
private fun EditorState.swapForPicture(picture: Node, images: Map<String, String>, name: String): Boolean = atRest {
    val old = (iconSwapTarget?.let { nodeMap[it] } ?: selectedNodes.singleOrNull())?.takeIf { it.type == NodeType.PATH } ?: return false
    val k = maxOf(old.w, old.h) / maxOf(picture.w, picture.h).coerceAtLeast(0.01f); val c = old.center()
    val w = picture.w * k; val h = picture.h * k
    iconSwapTarget = null; iconSheetFor = null
    checkpoint()
    document = document.copy(images = document.images + images)
    commit(nodes.map { if (it.id == old.id) picture.copy(id = old.id, name = "Icon / $name", parentId = old.parentId, x = c.x - w / 2f, y = c.y - h / 2f, w = w, h = h, rotation = old.rotation, opacity = old.opacity, reaction = old.reaction, interactions = old.interactions) else it }, record = false)
    Haptics.play(Haptic.CONFIRM)
    toast(tr("Icon replaced", "Иконка заменена"))
    return true
}

/** Puts one of the user's icons into the design, or in the place of the picked one. */
internal fun EditorState.placeMine(o: MyIcons.One, art: MyIcons.Art, swapping: Boolean) {
    val picture = art.nodes.filter { it.type != NodeType.GROUP && it.type != NodeType.FRAME }.singleOrNull()?.takeIf { it.type == NodeType.IMAGE }
    if (art.path == null && swapping && picture != null && swapForPicture(picture, art.images, o.name)) return
    val p = art.path ?: if (swapping) MyIcons.shape(art.nodes.filter { it.type != NodeType.GROUP && it.visible && it.type != NodeType.FRAME }, art.nodes.first().w, art.nodes.first().h) else null
    if (p != null) placeIcon(p, o.name) else importSvgText(o.svg, o.name)
}

private fun EditorState.isSwappingIcon() = iconSwapTarget != null || selectedNodes.singleOrNull()?.let { it.type == NodeType.PATH && it.name.isIconLayer() } == true

/** Takes icons in and says what came of it, by its reason. True when there is something to look at in the list. */
private suspend fun EditorState.takeIcons(files: List<Pair<String, ByteArray>>, pasted: Boolean = false): Boolean {
    if (files.isEmpty()) return false
    val r = MyIcons.add(files)
    Haptics.play(if (r.new.isNotEmpty()) Haptic.CONFIRM else Haptic.REJECT)
    toast(iconsSaid(r, files, pasted))
    return r.new.isNotEmpty() || r.same.isNotEmpty()
}

/** What came of adding, in words. */
internal fun iconsSaid(r: MyIcons.Added, files: List<Pair<String, ByteArray>>, pasted: Boolean): String = when {
    r.new.isNotEmpty() -> (if (r.new.size == 1) tr("Icon added", "Иконка добавлена") else tr("Icons added: ${r.new.size}", "Добавлено иконок: ${r.new.size}")) +
        if (r.bad > 0) tr(" · not icons: ${r.bad}", " · не подошло: ${r.bad}") else ""
    r.same.size == 1 -> tr("You already have this icon", "Такая иконка у вас уже есть")
    r.same.isNotEmpty() -> tr("You already have these icons", "Такие иконки у вас уже есть")
    pasted && files.all { it.second.decodeToString().isBlank() } -> tr("The clipboard is empty: copy SVG code first", "Буфер пуст: сначала скопируйте код SVG")
    pasted -> tr("There is no SVG code in the clipboard", "В буфере нет кода SVG")
    files.any { it.first.endsWith(".zip", true) } -> tr("There are no icons in this archive", "В этом архиве нет иконок")
    else -> tr("This file won’t do: SVG, PNG, JPG or XML is needed", "Файл не подходит: нужен SVG, PNG, JPG или XML")
}

/** The selection as one more of the user's icons. */
internal suspend fun EditorState.selectionToMyIcons(): Boolean {
    val roots = selectedNodes.filter { n -> n.parentId == null || n.parentId !in selection }
    val name = roots.firstOrNull()?.name.orEmpty().removePrefix("Icon / ").replace('/', ' ').replace('.', ' ')
    val svg = renderSvg(roots, document, nodes, curves = true)
    if (svg == null) { toast(tr("There is nothing to make an icon of", "Из этого иконку не сделать")); return false }
    return takeIcons(listOf("$name.svg" to svg))
}

/** Where a new icon comes from: files, the clipboard, or what is selected. */
@Composable
private fun AddIconMenu(state: EditorState, open: Boolean, onClose: () -> Unit, onAdded: () -> Unit) {
    val clip = LocalClipboardManager.current
    // (the editor's own scope: this menu goes away with the first icon that comes)
    fun go(f: suspend () -> Boolean) { onClose(); Haptics.play(Haptic.CLICK); state.work { if (f()) onAdded() } }
    DropdownMenu(open, onClose) {
        DropdownMenuItem(
            text = { Column { Text(tr("From files", "Из файлов")); Text(tr("SVG, PNG, JPG, XML, ZIP", "SVG, PNG, JPG, XML, ZIP"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
            leadingIcon = { Icon(Icons.Outlined.UploadFile, null) }, onClick = { go { state.takeIcons(app.maket.platform.pickAnyFiles(listOf("*/*"))) } },
        )
        DropdownMenuItem(
            text = { Column { Text(tr("From the clipboard", "Из буфера обмена")); Text(tr("SVG code from any site", "Код SVG с любого сайта"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
            leadingIcon = { Icon(Icons.Outlined.ContentPaste, null) }, onClick = { go { state.takeIcons(listOf("Icon.svg" to clip.getText()?.text.orEmpty().encodeToByteArray()), pasted = true) } },
        )
        if (state.selection.isNotEmpty() && state.iconSwapTarget == null) DropdownMenuItem(
            text = { Text(tr("From the selection", "Из выделенного")) }, leadingIcon = { Icon(Icons.Outlined.SelectAll, null) }, onClick = { go { state.selectionToMyIcons() } },
        )
    }
}

/** The user's icons: "Add" first, then the icons themselves. While there are none, one button that says what it does. */
@Composable
internal fun MyIconsTab(state: EditorState, query: String, compact: Boolean, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    LaunchedEffect(Unit) { MyIcons.load() }
    val swapping = state.isSwappingIcon()
    val q = query.trim().lowercase()
    val shown = MyIcons.list.let { l -> if (q.isEmpty()) l else l.filter { q in it.name.lowercase() } }
    val grid = rememberLazyGridState()
    var menu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val added = { scope.launch { grid.animateScrollToItem(0) }; Unit }
    val tops = rememberIconTops(state, "my")
    val byId = remember(MyIcons.list) { MyIcons.list.associateBy { it.id } }
    val use = { o: MyIcons.One, art: MyIcons.Art -> state.placeMine(o, art, swapping); tops.used(o.id); if (compact && !swapping) onClose() }
    LazyVerticalGrid(
        state = grid, columns = GridCells.Adaptive(68.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 8.dp).sheetWindow(grid),
    ) {
        if (MyIcons.list.isEmpty()) item(key = "first", span = { GridItemSpan(maxLineSpan) }) {
            Box {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(if (e) 20.dp else 12.dp)).background(colors.secondaryContainer).clickable { Haptics.play(Haptic.CLICK); menu = true }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.primary), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, null, Modifier.size(24.dp), tint = colors.onPrimary) }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(tr("Add your own icon", "Добавить свою иконку"), style = MaterialTheme.typography.titleSmall, color = colors.onSecondaryContainer)
                        Text(tr("SVG, PNG or JPG, at hand in every project", "SVG, PNG или JPG, будет во всех проектах"), style = MaterialTheme.typography.bodySmall, color = colors.onSecondaryContainer)
                    }
                }
                AddIconMenu(state, menu, { menu = false }, added)
            }
        } else {
            if (q.isEmpty()) iconTops(tops, { it in byId }) { id, hold -> byId[id]?.let { o -> MineItem(o, measurer, tops = tops, onHold = hold, onUse = use) } }
            if (q.isEmpty() && (tops.stars.any { it in byId } || tops.recent(1) { it in byId }.isNotEmpty())) item(key = "h-all", span = { GridItemSpan(maxLineSpan) }) {
                Text(tr("All icons", "Все иконки"), style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 4.dp))
            }
            if (q.isEmpty()) item(key = "add") {
                Box {
                    Column(
                        Modifier.fillMaxWidth().clip(if (e) RoundedCornerShape(16.dp) else MaterialTheme.shapes.medium).background(colors.secondaryContainer).clickable { Haptics.play(Haptic.CLICK); menu = true }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(30.dp), tint = colors.onSecondaryContainer)
                        Spacer(Modifier.height(4.dp))
                        TileLabel(tr("Add", "Добавить"))
                    }
                    AddIconMenu(state, menu, { menu = false }, added)
                }
            }
            items(shown.size, key = { "my-" + shown[it].id }) { i -> MineItem(shown[i], measurer, tops = tops, onUse = use) }
            item(key = "note", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (shown.isEmpty()) tr("Nothing found", "Ничего не найдено") else if (swapping) tr("Tap an icon to replace the selected one", "Нажмите на иконку, чтобы заменить выбранную") else tr("Hold an icon to rename or delete it", "Удерживайте иконку, чтобы переименовать или удалить"),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** One icon in a list: a tap uses it, holding it offers a new name or removal. */
@Composable
private fun MineItem(o: MyIcons.One, measurer: androidx.compose.ui.text.TextMeasurer, modifier: Modifier = Modifier, tops: IconTops? = null, onHold: (() -> Unit)? = null, onUse: (MyIcons.One, MyIcons.Art) -> Unit) {
    val art = remember(o.id) { MyIcons.art(o) } ?: return
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val fresh = o.id in MyIcons.fresh
    // The mark of a new one goes out by itself
    if (fresh) LaunchedEffect(o.id) { kotlinx.coroutines.delay(4000); MyIcons.fresh -= o.id }
    Box(modifier) {
        MineTile(o, art, measurer, fresh, onHold = onHold ?: { menu = true; Haptics.play(Haptic.LONG_PRESS) }) { MyIcons.fresh = emptySet(); onUse(o, art) }
        if (tops != null) StarMark(o.id in tops, { tops.star(o.id) }, Modifier.align(Alignment.TopEnd), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f), room = 26.dp, size = 15.dp)
        DropdownMenu(menu, { menu = false }) {
            if (tops != null) StarItem(tops, o.id) { menu = false }
            DropdownMenuItem(text = { Text(tr("Rename", "Переименовать")) }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; renaming = true })
            DropdownMenuItem(text = { Text(tr("Delete", "Удалить")) }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; scope.launch { MyIcons.delete(o.id) } })
        }
    }
    if (renaming) RenameDialog(tr("Rename icon", "Переименовать иконку"), o.name, onConfirm = { n -> renaming = false; scope.launch { MyIcons.rename(o.id, n) } }, onDismiss = { renaming = false })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MineTile(o: MyIcons.One, art: MyIcons.Art, measurer: androidx.compose.ui.text.TextMeasurer, fresh: Boolean, onHold: () -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val bg by androidx.compose.animation.animateColorAsState(if (fresh) colors.primaryContainer else if (e) colors.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent, app.maket.ui.Motion.effects(), label = "mine")
    Column(
        Modifier.clip(if (e) RoundedCornerShape(16.dp) else MaterialTheme.shapes.medium).background(bg)
            .combinedClickable(onLongClick = onHold) { Haptics.play(Haptic.CLICK); onClick() }.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val tint = if (fresh) colors.onPrimaryContainer else colors.onSurface
        if (art.path != null) Canvas(Modifier.size(30.dp)) { val k = size.width / 24f; scale(k, k, Offset.Zero) { drawPath(art.path, tint) } }
        else ComponentPreview(art.nodes, measurer, Modifier.size(30.dp), maxScale = 8f, room = 0.dp, images = art.images)
        Spacer(Modifier.height(4.dp))
        TileLabel(o.name)
    }
}
