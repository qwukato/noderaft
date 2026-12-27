// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.text.TextMeasurer
import app.maket.editor.EditorState
import app.maket.editor.bindProp
import app.maket.editor.combineAsVariants
import app.maket.editor.currentPropValue
import app.maket.editor.detachInstance
import app.maket.editor.effectiveCap
import app.maket.editor.effectiveJoin
import app.maket.editor.instanceBuild
import app.maket.editor.layoutNodeCached
import app.maket.editor.outline
import app.maket.editor.rebuildInstance
import app.maket.editor.resetInstance
import app.maket.editor.setInstanceProp
import app.maket.editor.setVariant
import app.maket.editor.tall
import app.maket.editor.toSegs
import app.maket.editor.variantProps
import app.maket.editor.variantName
import app.maket.editor.variantAxes
import app.maket.figma.Mat
import app.maket.model.ColorVar
import app.maket.model.CompProp
import app.maket.model.CompPropType
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Flow
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.bounds
import app.maket.model.Pt
import app.maket.model.SavedStyle
import app.maket.model.Seg
import app.maket.model.VarMode
import app.maket.model.applyConstraints
import app.maket.model.center
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.model.resizeComponent
import app.maket.model.rotateSubtree
import app.maket.model.scaleKeepingFixed
import app.maket.model.scaledContent
import app.maket.model.unionBounds
import app.maket.model.withSize
import app.maket.model.withVariables
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Said to the plugin as its own mistake. */
internal class Refusal(message: String) : Exception(message)

/**
 * The design as a running plugin has it: a copy it may turn upside down while the person goes on looking at the real one. Everything here
 * happens on the plugin's thread; layers never share what they have worked out for themselves (outlines, measured texts) with the screen.
 */
internal class Stage(design: Document, private val measurer: TextMeasurer) {
    /** A layer: [source] is the editor's own object while nothing has been changed in it. */
    class Item(var node: Node, var source: Node?) {
        var parent: Item? = null
        lateinit var sheet: Sheet
        val kids = ArrayList<Item>()
        // Where the plugin thinks it stands, counted from the frame around it
        var x = 0f; var y = 0f; var w = 0f; var h = 0f; var turn = 0f
        /** A text in a box taller than itself (Figma's fixed size), not at the top of it: the box's height, and where in it the text stands (0.5, 1). */
        var box = 0f; var stand = 0f
        /** Its place in the box is to be worked out anew. */
        var loose = false
        fun down() = if (box > 0f && stand > 0f && node.rotation == 0f && parent?.node?.layout == null) max(0f, (box - node.h) * stand) else 0f
        val id get() = node.id
        val isGroup get() = node.type == NodeType.GROUP
    }
    class Sheet(var page: Page) {
        val tops = ArrayList<Item>()
        var open = false
        /** The plugin has been told what is on it. */
        var told = false
        var changed = false
    }

    var doc: Document = design
        private set
    var sheets = design.pages.map(::Sheet)
        private set
    private val items = HashMap<String, Item>()
    val shapes = Shapes(design).also { s -> s.propName = { id -> "${propNames[id] ?: "Property"}#$id" } }
    private val propNames = HashMap<String, String>()
    private val propDefaults = HashMap<String, JsonElement>()
    private val sections = HashSet<String>()
    private val written = LinkedHashMap(design.pluginData)
    var changed = false
        get() = field || later.isNotEmpty()
        private set
    /** What of the file besides layers a plugin has changed. */
    private var stylesNow = design.styles
    private var modesNow = design.varModes
    private var varsNow = design.colorVars

    init { noteProps(design.pages.asSequence().flatMap { it.nodes }) }
    private fun noteProps(nodes: Sequence<Node>) { for (n in nodes) for (p in n.componentProps) propNames[p.id] = p.name }

    // ---------------------------------------------------------------- what the plugin is told

    /** What has changed besides what the plugin did itself. */
    inner class News {
        private val rows = LinkedHashSet<Item>()
        private val fresh = HashSet<String>()
        private val lists = LinkedHashSet<Any>()
        private val geo = LinkedHashSet<Item>()
        private val gone = ArrayList<String>()
        var pages = false
        val isEmpty get() = rows.isEmpty() && lists.isEmpty() && geo.isEmpty() && gone.isEmpty() && !pages
        fun row(i: Item, new: Boolean = false) { if (i.sheet.told) { rows += i; if (new) fresh += i.id } }
        fun kids(of: Item?, sheet: Sheet) { if (sheet.told) lists += of ?: sheet }
        fun place(i: Item) { if (i.sheet.told) geo += i }
        fun lost(id: String) { gone += id }
        fun write(say: Say) = with(say) {
            if (pages) list("pages") { for (s in sheets) pageLine(s.page) }
            if (gone.isNotEmpty()) list("gone") { gone.forEach { put(null, it) } }
            if (rows.isNotEmpty()) { list("rows") { rows.forEach { row(it) } }; if (fresh.isNotEmpty()) list("fresh") { fresh.forEach { put(null, it) } } }
            if (lists.isNotEmpty()) list("kids") { for (l in lists) list { if (l is Item) { put(null, l.id); list { l.kids.forEach { put(null, it.id) } } } else { l as Sheet; put(null, l.page.id); list { l.tops.forEach { put(null, it.id) } } } } }
            val g = geo.filter { it !in rows }
            if (g.isNotEmpty()) list("geo") { for (i in g) list { put(null, i.id); put(null, i.x); put(null, i.y); put(null, i.w); put(null, i.h); put(null, i.turn) } }
        }
        override fun toString() = Say().obj { write(this) }.toString()
    }

    private fun Say.pageLine(p: Page) = list {
        put(null, p.id); put(null, p.name)
        obj { if (p.background != 0L) color("bg", p.background, true); list("flows") { for (f in p.flows) obj { put("nodeId", f.frameId); put("name", f.name) } } }
    }
    fun pageLines(say: Say) = say.list("pages") { for (s in sheets) pageLine(s.page) }

    private fun kind(n: Node) = when (n.type) {
        NodeType.FRAME -> if (n.isComponentSet) "S" else if (n.isComponent) "C" else if (n.mainId != null) "I" else if (n.id in sections) "X" else "F"
        NodeType.GROUP -> "G"; NodeType.RECT, NodeType.IMAGE -> "R"; NodeType.ELLIPSE -> "E"; NodeType.POLYGON -> "P"; NodeType.STAR -> "A"; NodeType.TEXT -> "T"
        NodeType.LINE -> if (n.plainLine()) "L" else "V"; NodeType.PATH -> "V"
    }
    private fun Say.row(i: Item) = list {
        val n = i.node
        locate(i)
        put(null, n.id); put(null, kind(n)); put(null, n.name)
        put(null, (if (n.visible) 1 else 0) or (if (n.locked) 2 else 0) or when (n.layout?.direction) { LayoutDirection.HORIZONTAL -> 4; LayoutDirection.VERTICAL -> 8; else -> 0 })
        put(null, i.x); put(null, i.y); put(null, i.w); put(null, i.h); put(null, i.turn)
    }

    /** Everything on a page, each layer after the one it is in. */
    fun page(id: String): String {
        val s = sheet(id)
        s.told = true
        val say = Say(1 shl 14); val up = ArrayList<Int>()
        say.obj {
            list("rows") { fun walk(l: List<Item>, at: Int) { for (i in l) { val me = up.size; up += at; row(i); walk(i.kids, me) } }; walk(s.tops, -1) }
            list("up") { up.forEach { put(null, it) } }
        }
        return say.toString()
    }

    fun where(id: String): String? { for (s in sheets) { if (!s.open && s.page.nodes.none { it.id == id }) continue; open(s); if (items[id]?.sheet === s) return s.page.id }; return null }

    fun look(ids: List<String>): String = Say(1024).obj { for (id in ids) items[id]?.let { i -> obj(id) { with(shapes) { look(i.node, i.parent?.node, i.isGroup) } } } }.toString()

    /** The main components the likenesses in a layer are of. */
    fun wells(id: String): String = Say(128).list { val seen = HashSet<String>(); items[id]?.each { i -> i.node.mainId?.let { if (seen.add(it)) put(null, it) } } }.toString()

    fun data(id: String): String? = written[id]

    // ---------------------------------------------------------------- pages and layers

    fun sheet(id: String): Sheet = (sheets.firstOrNull { it.page.id == id } ?: throw Refusal("There is no page $id")).also(::open)

    private fun open(s: Sheet) {
        if (s.open) return
        s.open = true
        fill(s, s.page.nodes)
    }
    private fun fill(s: Sheet, nodes: List<Node>) {
        for (n in nodes) items[n.id] = Item(n.copy(), n).also { it.sheet = s }
        for (n in nodes) { val i = items.getValue(n.id); val p = n.parentId?.let { items[it] }; i.parent = p; (p?.kids ?: s.tops) += i }
    }

    fun item(id: String): Item = items[id] ?: where(id)?.let { items[id] } ?: throw Refusal("The node with id \"$id\" does not exist")
    fun peek(id: String): Item? = items[id]

    /** What has to be laid out anew when this has changed: up to a frame that doesn't care how big what is in it is (a plain one). */
    private fun Item.part(): Item { var i = this; while (true) { val p = i.parent ?: return i; if (p.node.type == NodeType.FRAME && (p.node.layout?.direction ?: LayoutDirection.NONE) == LayoutDirection.NONE) return i; i = p } }
    private fun Item.each(f: (Item) -> Unit) { f(this); for (k in kids) k.each(f) }
    private fun Item.list(): ArrayList<Node> = ArrayList<Node>().also { o -> each { o += it.node } }
    private fun Sheet.list(): ArrayList<Node> = ArrayList<Node>().also { o -> tops.forEach { t -> t.each { o += it.node } } }

    private fun set(i: Item, n: Node) { if (i.node !== n && i.node != n) { i.node = n; i.source = null; i.sheet.changed = true; changed = true } }

    // ---------------------------------------------------------------- places

    private fun Node.plainLine() = type == NodeType.LINE && points.size == 2 && points.none { it.hasHandles }

    /** The layer's own corner and turn, on the page. */
    private fun Node.stand(): Mat {
        if (type == NodeType.GROUP) return Mat(1.0, 0.0, x.toDouble(), 0.0, 1.0, y.toDouble())
        val r = rotation * PI / 180.0; val co = cos(r); val si = sin(r); val c = center()
        val m = Mat(co, -si, 0.0, si, co, 0.0)
        val at = Mat(co, -si, c.x - m.x(w / 2.0, h / 2.0), si, co, c.y - m.y(w / 2.0, h / 2.0))
        if (!plainLine()) return at
        val a = points[0]; val b = points[1]; val t = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
        return at * Mat(cos(t), -sin(t), a.x.toDouble(), sin(t), cos(t), a.y.toDouble())
    }
    private fun Node.wide() = if (plainLine()) hypot(points[1].x - points[0].x, points[1].y - points[0].y) else w
    private fun Node.high() = if (plainLine()) 0f else h

    private fun Node.stood(m: Mat, nw: Float, nh: Float): Node {
        if (plainLine()) {
            val ax = m.e.toFloat(); val ay = m.f.toFloat(); val bx = m.x(nw.toDouble(), 0.0).toFloat(); val by = m.y(nw.toDouble(), 0.0).toFloat()
            val l = min(ax, bx); val t = min(ay, by)
            return copy(x = l, y = t, w = abs(bx - ax), h = abs(by - ay), rotation = 0f, points = listOf(points[0].copy(x = ax - l, y = ay - t), points[1].copy(x = bx - l, y = by - t)))
        }
        val n = if (nw != w || nh != h) withSize(nw, nh) else this
        if (type == NodeType.GROUP) return n.copy(x = m.e.toFloat(), y = m.f.toFloat())
        val deg = (atan2(m.b, m.a) * 180.0 / PI).toFloat().let { if (abs(it) < 0.0005f) 0f else it }
        return n.copy(x = (m.x(nw / 2.0, nh / 2.0) - nw / 2.0).toFloat(), y = (m.y(nw / 2.0, nh / 2.0) - nh / 2.0).toFloat(), rotation = deg)
    }

    private fun base(i: Item): Mat { var p = i.parent; while (p != null && p.isGroup) p = p.parent; return p?.node?.stand() ?: Mat.One }

    /** Notes where the layer stands; true if the plugin thought otherwise. */
    private fun locate(i: Item): Boolean {
        val b = base(i); val m = i.node.stand()
        val r = if (b.b == 0.0 && b.a == 1.0) Mat(m.a, m.c, m.e - b.e, m.b, m.d, m.f - b.f) else (b.inverse() ?: Mat.One) * m
        val x = tidy(r.e); val y = tidy(r.f - i.down()); val t = tidy(-atan2(r.b, r.a) * 180.0 / PI).let { if (abs(it) < 0.001f) 0f else it }
        val w = tidy(i.node.wide().toDouble()); val down = i.down(); val h = if (down > 0f) i.box else tidy(i.node.high().toDouble())
        fun off(a: Float, b: Float) = abs(a - b) > 0.004f
        val new = off(x, i.x) || off(y, i.y) || off(w, i.w) || off(h, i.h) || off(t, i.turn)
        if (new) { i.x = x; i.y = y; i.w = w; i.h = h; i.turn = t }
        return new
    }

    private fun local(x: Float, y: Float, turn: Float): Mat { if (turn == 0f) return Mat(1.0, 0.0, x.toDouble(), 0.0, 1.0, y.toDouble()); val r = turn * PI / 180.0; return Mat(cos(r), sin(r), x.toDouble(), -sin(r), cos(r), y.toDouble()) }

    /** Everything inside goes along when a layer moves or turns. */
    private fun carry(i: Item, d: Mat) {
        for (k in i.kids) {
            val n = k.node
            set(k, if (d.a == 1.0 && d.b == 0.0) n.copy(x = (n.x + d.e).toFloat(), y = (n.y + d.f).toFloat()) else if (k.isGroup) n else n.stood(d * n.stand(), n.wide(), n.high()))
            carry(k, d)
        }
    }

    private fun stand(i: Item, x: Float, y: Float, turn: Float, w: Float, h: Float) {
        if (i.box > 0f) i.box = h
        val was = i.node.stand(); val to = base(i) * local(x, y + i.down(), if (i.isGroup) 0f else turn)
        set(i, i.node.stood(to, w, if (i.box > 0f) i.node.h else h))
        if (i.kids.isNotEmpty() && !i.isGroup) { val d = to * (was.inverse() ?: Mat.One); if (abs(d.a - 1) > 1e-9 || abs(d.b) > 1e-9 || abs(d.e) > 1e-6 || abs(d.f) > 1e-6) carry(i, d) }
        i.x = x; i.y = y; i.w = w; i.h = h; i.turn = turn
    }

    // ---------------------------------------------------------------- the plugin's list of changes

    private val unlaid = LinkedHashSet<Item>()
    private fun disturbed(i: Item) { unlaid += i.part(); touchMain(i) }

    fun ops(text: String): String? {
        val news = News()
        for (e in Json.parseToJsonElement(text) as JsonArray) {
            val a = e.arr()
            fun s(k: Int) = a[k].str().orEmpty()
            when (s(0)) {
                "n" -> made(s(1), s(2), s(3))
                "p" -> put(s(1), s(2), a[3].num()?.toInt() ?: 0)
                "d" -> drop(items[s(1)] ?: continue, null)
                "s" -> change(items[s(1)] ?: continue, a[2] as JsonObject, news)
                "styles" -> styles(a[1].arr())
                "vars" -> variables(a[1] as JsonObject)
                "sel" -> { selected = s(1) to a[2].arr().mapNotNull { it.str() } }
            }
        }
        settle(news)
        return if (news.isEmpty) null else news.toString()
    }
    /** The page and the layers the plugin has picked on it, until the editor takes them. */
    var selected: Pair<String, List<String>>? = null

    private fun made(id: String, type: String, parent: String) {
        val p = items[parent]; val s = p?.sheet ?: sheet(parent)
        val at = p?.let { x -> var c: Item? = x; while (c != null && c.isGroup) c = c.parent; c?.node?.stand() }
        val n = Node(id, when (type) {
            "FRAME", "COMPONENT", "SECTION" -> NodeType.FRAME; "GROUP" -> NodeType.GROUP; "ELLIPSE" -> NodeType.ELLIPSE; "POLYGON" -> NodeType.POLYGON; "STAR" -> NodeType.STAR; "LINE" -> NodeType.LINE; "TEXT" -> NodeType.TEXT; "VECTOR" -> NodeType.PATH; else -> NodeType.RECT
        }, "", p?.id, at?.e?.toFloat() ?: 0f, at?.f?.toFloat() ?: 0f, 100f, if (type == "LINE") 0f else 100f, clip = type == "FRAME" || type == "COMPONENT", isComponent = type == "COMPONENT",
            points = if (type == "LINE") listOf(Pt(0f, 0f), Pt(100f, 0f)) else emptyList())
        if (type == "SECTION") sections += id
        val i = Item(n, null); i.sheet = s; i.parent = p
        items[id] = i; (p?.kids ?: s.tops) += i
        s.changed = true; changed = true
        disturbed(i)
    }

    private fun put(id: String, parent: String, at: Int) {
        val i = items[id] ?: return
        val p = items[parent]; val s = p?.sheet ?: sheet(parent)
        disturbed(i)
        (i.parent?.kids ?: i.sheet.tops).remove(i)
        i.sheet.changed = true
        unlaid -= i
        val was = i.parent
        i.parent = p
        (p?.kids ?: s.tops).let { it.add(at.coerceIn(0, it.size), i) }
        if (i.sheet !== s) i.each { it.sheet = s }
        s.changed = true; changed = true
        set(i, i.node.copy(parentId = p?.id, part = if (p == null || was !== p) null else i.node.part).let { n -> if (p?.node?.layout == null && was?.node?.layout != null) n.copy(fillW = false, fillH = false, absolute = false) else n })
        // Its numbers stay, counted now from where it is
        stand(i, i.x, i.y, i.turn, i.w, i.h)
        disturbed(i)
    }

    private fun drop(i: Item, news: News?) {
        disturbed(i)
        (i.parent?.kids ?: i.sheet.tops).remove(i)
        unlaid -= i
        i.sheet.changed = true; changed = true
        i.each { items.remove(it.id); written.remove(it.id); news?.lost(it.id) }
    }

    private fun change(i: Item, o: JsonObject, news: News) {
        val moves = "x" in o; val sizes = "width" in o
        if (moves || sizes || "name" in o && o.b("visible") != i.node.visible || "textAutoResize" in o || "layoutMode" in o || "layoutGrow" in o || "strokes" in o) disturbed(i) else touchMain(i)
        if (moves || sizes) stand(i, o.f("x") ?: i.x, o.f("y") ?: i.y, o.f("rotation") ?: i.turn, o.f("width") ?: i.w, o.f("height") ?: i.h)
        if ("textAutoResize" in o) {
            // (the text's own height comes later, from its letters: the box waits for it)
            val k = when (o.s("textAlignVertical")) { "CENTER" -> 0.5f; "BOTTOM" -> 1f; else -> 0f }
            val was = i.down(); val b = if (o.s("textAutoResize") == "NONE" && k > 0f) (if (i.box > 0f) i.box else i.h) else 0f
            if (b != i.box || k != i.stand) { set(i, i.node.copy(y = i.node.y - was)); i.box = b; i.stand = k; i.loose = b > 0f }
        }
        if ("layoutMode" in o) { if (o.b("fillsW") == true) needsW += i.id else needsW -= i.id; if (o.b("fillsH") == true) needsH += i.id else needsH -= i.id }
        var n = shapes.change(i.node, o, i.parent?.node)
        if ("componentPropertyReferences" in o) {
            // A layer tied to a property says what the property is worth to begin with
            val was = n
            n.propText?.let { propDefaults[it].str() }?.let { v -> if (n.type == NodeType.TEXT && n.text != v) n = n.copy(text = v, spans = emptyList()) }
            n.propVisible?.let { propDefaults[it].yes() }?.let { v -> if (n.visible != v) n = n.copy(visible = v) }
            if (n !== was) { set(i, n); disturbed(i); news.row(i) }
        }
        set(i, n)
        if ("data" in o) { val d = o["data"].obj(); if (d == null || d.values.all { it.obj()?.isEmpty() == true || it.str() == "" }) written.remove(i.id) else written[i.id] = d.toString(); changed = true }
    }
    fun writeData(id: String, json: String?) { if (json == null) written.remove(id) else written[id] = json; changed = true }

    // ---------------------------------------------------------------- putting things in order

    private fun fit(list: List<Node>): List<Node> = list.map { n ->
        if (n.type != NodeType.TEXT) return@map n
        val r = measurer.layoutNodeCached(n)
        val w = if (n.autoWidth) r.size.width.toFloat() else n.w; val h = r.tall(n)
        if (w == n.w && h == n.h) n else if (n.rotation == 0f) n.copy(w = w, h = h) else n.stood(n.stand(), w, h)
    }

    /** Frames that hugged what is in them and now fill the frame around them: across one that hugs, too, they still say how much they need. */
    private val needsW = HashSet<String>()
    private val needsH = HashSet<String>()

    /** What is in a frame keeps its distance from the sides it is held by; in auto layout that goes only for layers outside of the flow. */
    private fun List<Node>.keptBy(old: Node, new: Node): List<Node> {
        if (new.layout == null || new.layout.direction == LayoutDirection.NONE) return applyConstraints(old, new)
        val free = filter { it.parentId == new.id && it.absolute && (it.constraintH != 0 || it.constraintV != 0) }; if (free.isEmpty()) return this
        val flow = HashMap<String, Node>(); for (n in this) if (n.parentId == new.id && !n.absolute) flow[n.id] = n
        return map { if (it.id in flow) it.copy(constraintH = 0, constraintV = 0) else it }.applyConstraints(old, new).map { flow[it.id] ?: it }
    }

    /** [laidOut], and then what is held by the sides of frames that have become bigger or smaller by it. */
    private fun inOrder(list: List<Node>): List<Node> {
        val laid = laidOut(list)
        if (laid === list || list.none { it.constraintH != 0 || it.constraintV != 0 }) return laid
        val was = HashMap<String, Node>(list.size * 2); for (n in list) was[n.id] = n
        var out = laid; var moved = false
        for (n in laid) {
            if (n.type != NodeType.FRAME || n.rotation != 0f || n.mainId != null) continue
            val o = was[n.id] ?: continue
            if (abs(o.w - n.w) < 0.01f && abs(o.h - n.h) < 0.01f) continue
            val now = out.keptBy(n.copy(w = o.w, h = o.h), n)
            if (now !== out) { out = now; moved = true }
        }
        return if (moved) laidOut(out) else laid
    }

    /** Auto layout. Cards that fill a row which hugs them: the row is as tall as the tallest needs, and all of them are as tall as the row. */
    private fun laidOut(list: List<Node>): List<Node> {
        if (list.none { it.fillW || it.fillH }) return list.normalized()
        val at = HashMap<String, Node>(list.size * 2); for (n in list) at[n.id] = n
        fun needs(n: Node, wide: Boolean): Boolean {
            if (n.absolute || !n.visible || !(if (wide) n.fillW else n.fillH)) return false
            val own = n.layout?.takeIf { it.direction != LayoutDirection.NONE } ?: return false
            val up = n.parentId?.let { at[it] }?.layout?.takeIf { it.direction != LayoutDirection.NONE && !it.wraps } ?: return false
            if ((up.direction == LayoutDirection.HORIZONTAL) == wide) return false
            return if (wide) up.hugsW && (own.hugsW || n.id in needsW) else up.hugsH && (own.hugsH || n.id in needsH)
        }
        val w = list.filterTo(ArrayList()) { needs(it, true) }.mapTo(HashSet()) { it.id }; val h = list.filterTo(ArrayList()) { needs(it, false) }.mapTo(HashSet()) { it.id }
        if (w.isEmpty() && h.isEmpty()) return list.normalized()
        fun hold(n: Node, hugs: Boolean) = n.layout!!.let { l -> l.copy(hugW = if (n.id in w) hugs else l.hugsW, hugH = if (n.id in h) hugs else l.hugsH) }
        val free = list.map { if (it.id in w || it.id in h) it.copy(layout = hold(it, true)) else it }.normalized()
        val most = HashMap<String, Pair<Float, Float>>()
        for (n in free) if (n.visible && !n.absolute && n.parentId != null) { val b = n.bounds(); val m = most[n.parentId]; most[n.parentId] = maxOf(m?.first ?: 0f, b.width) to maxOf(m?.second ?: 0f, b.height) }
        return free.map { n -> if (n.id !in w && n.id !in h) n else { val m = most.getValue(n.parentId!!); n.copy(w = if (n.id in w) m.first else n.w, h = if (n.id in h) m.second else n.h, layout = hold(n, false)) } }.normalized()
    }

    /** Texts take their size, auto layout puts its layers in their places, groups close around what is in them, instances follow their components. */
    private fun settle(news: News) {
        var guard = 0
        while (guard++ < 6) {
            // (what an unlaid part stands in may have become auto layout since)
            val parts = unlaid.filter { items[it.id] === it }.mapTo(LinkedHashSet()) { it.part() }
            for (t in parts) {
                var up = t.parent; while (up != null && up !in parts) up = up.parent
                if (up != null) continue
                val whole = t.list(); val at = t.node.parentId
                if (at != null) whole[0] = t.node.copy(parentId = null)
                var laid = inOrder(fit(whole))
                if (at != null) laid = laid.map { if (it.id == t.id) it.copy(parentId = at) else it }
                for (n in laid) items[n.id]?.let { i ->
                    if (i.box > 0f && n.rotation == 0f && i.parent?.node?.layout == null) { val top = if (i.loose) n.y else n.y - i.down(); i.loose = false; set(i, n); val d = i.down(); if (n.y != top + d) set(i, n.copy(y = top + d)) } else set(i, n)
                }
                t.each { if (locate(it)) news.place(it) }
            }
            unlaid.clear()
            if (!follow(news)) break
        }
    }

    // ---- main components: what they were before they were touched

    private val mainsBefore = LinkedHashMap<String, List<Node>>()
    private var instancesOf: HashMap<String, Int>? = null
    private fun hasInstances(main: String): Boolean = (instancesOf ?: HashMap<String, Int>().also { m ->
        for (s in sheets) { if (s.open) s.tops.forEach { t -> t.each { i -> i.node.mainId?.let { m[it] = (m[it] ?: 0) + 1 } } } else for (n in s.page.nodes) n.mainId?.let { m[it] = (m[it] ?: 0) + 1 } }
        instancesOf = m
    })[main] != null

    private fun touchMain(i: Item) {
        var p: Item? = i
        while (p != null) { if (p.node.isComponent && p.id !in mainsBefore && hasInstances(p.id)) mainsBefore[p.id] = p.list(); p = p.parent }
    }

    /** Instances follow their components. True: something has moved again. */
    private fun follow(news: News): Boolean {
        if (mainsBefore.isEmpty()) return false
        val now = LinkedHashMap(mainsBefore); mainsBefore.clear()
        var any = false
        for ((id, before) in now) {
            val main = items[id] ?: continue
            val after = main.list()
            if (before.size == after.size && before.indices.all { before[it] === after[it] }) continue
            for (s in sheets) { if (!s.open && s.page.nodes.any { it.mainId == id }) open(s) }
            for (inst in items.values.filter { it.node.mainId == id && it.sheet.open }) {
                if (items[inst.id] !== inst) continue
                touchMain(inst)
                val list = inst.list()
                val root = list[0]
                val built = (listOf(root.copy(parentId = null)) + list.drop(1)).rebuildInstance(inst.id, before, after, ::fit, ::subOf).map { if (it.id == inst.id) it.copy(parentId = root.parentId) else it }
                adoptUnder(inst, built, news)
                unlaid += inst.part(); any = true
            }
        }
        return any
    }

    private fun subOf(id: String): List<Node>? { val i = runCatching { item(id) }.getOrNull() ?: return null; val m = if (i.node.isComponentSet) i.kids.firstOrNull { it.node.isComponent } else i.takeIf { it.node.isComponent }; return m?.list() }

    // ---------------------------------------------------------------- lists of layers made elsewhere

    /** What is in [root] becomes [list] (its first is the root itself, parents before children). */
    private fun adoptUnder(root: Item, list: List<Node>, news: News) {
        val keep = list.mapTo(HashSet()) { it.id }
        root.each { i -> if (i.id !in keep) { items.remove(i.id); written.remove(i.id); news.lost(i.id) } }
        val new = ArrayList<Item>()
        for (n in list) { val i = items[n.id]; if (i == null) { items[n.id] = Item(n, null).also { it.sheet = root.sheet; new += it } } else if (i.node != n) { set(i, n); news.row(i) } }
        val tree = list.groupBy { it.parentId }
        for (n in list) {
            val i = items.getValue(n.id); val kids = tree[n.id].orEmpty().map { items.getValue(it.id) }
            if (kids != i.kids) { i.kids.clear(); i.kids += kids; kids.forEach { it.parent = i }; news.kids(i, i.sheet) }
        }
        for (i in new) news.row(i, true)
        root.sheet.changed = true; changed = true
    }

    /** New layers ([nodes], the roots first of their branches) go on top of what is in [parent] (or on the page). */
    private fun insert(nodes: List<Node>, parent: Item?, s: Sheet, news: News, at: Int = -1): List<Item> {
        val roots = ArrayList<Item>(); val ids = nodes.mapTo(HashSet()) { it.id }
        for (n in nodes) items[n.id] = Item(n, null).also { it.sheet = s }
        var k = at
        for (n in nodes) {
            val i = items.getValue(n.id); val p = n.parentId?.takeIf { it in ids }?.let { items[it] }
            if (p != null) { i.parent = p; p.kids += i } else { i.parent = parent; val l = parent?.kids ?: s.tops; if (k < 0) l += i else l.add((k++).coerceAtMost(l.size), i); if (n.parentId != parent?.id) i.node = n.copy(parentId = parent?.id); roots += i }
        }
        for (n in nodes) news.row(items.getValue(n.id), true)
        news.kids(parent, s)
        for (n in nodes) items.getValue(n.id).let { if (it.kids.isNotEmpty()) news.kids(it, s) }
        noteProps(nodes.asSequence())
        s.changed = true; changed = true; instancesOf = null
        roots.forEach { unlaid += it.part(); touchMain(it) }
        return roots
    }

    /** The page's layers are [list] now. */
    private fun adopt(s: Sheet, list: List<Node>, news: News, sources: Boolean) {
        val was = HashMap<String, Item>(); s.tops.forEach { t -> t.each { was[it.id] = it } }
        val keep = list.mapTo(HashSet(list.size * 2)) { it.id }
        for ((id, i) in was) if (id !in keep && items[id] === i) { items.remove(id); written.remove(id); news.lost(id) }
        val new = HashSet<Item>()
        for (n in list) {
            val i = was[n.id]
            if (i == null) { items[n.id] = Item(if (sources) n.copy() else n, if (sources) n else null).also { it.sheet = s; new += it } }
            else if (if (sources) i.source !== n else i.node !== n) {
                val same = i.node == n
                if (!same) { i.node = if (sources) n.copy() else n; news.row(i) }
                i.source = if (sources) n else if (same) i.source else null
                if (!same && !sources) { s.changed = true; changed = true }
            }
        }
        val tree = LinkedHashMap<String?, ArrayList<Item>>()
        for (n in list) tree.getOrPut(n.parentId?.takeIf { it in keep }) { ArrayList() } += items.getValue(n.id)
        fun same(a: List<Item>, b: List<Item>) = a.size == b.size && a.indices.all { a[it] === b[it] }
        val tops = tree[null].orEmpty()
        if (!same(tops, s.tops)) { s.tops.clear(); s.tops += tops; news.kids(null, s) }
        tops.forEach { it.parent = null }
        for (n in list) { val i = items.getValue(n.id); val k = tree[n.id].orEmpty(); if (!same(k, i.kids)) { i.kids.clear(); i.kids += k; news.kids(i, s) }; k.forEach { it.parent = i } }
        for (i in new) news.row(i, true)
        if (!sources) { s.changed = true; changed = true }
        instancesOf = null
        // Layers whose fields are as they were may stand elsewhere all the same: what is around them has moved
        s.tops.forEach { t -> t.each { if (locate(it)) news.place(it) } }
        noteProps(list.asSequence())
    }

    // ---------------------------------------------------------------- back to the editor

    /** The whole design as it is now. */
    fun snapshot(): Document {
        if (later.isNotEmpty()) { val l = later; later = emptyMap(); doc = doc.copy(images = doc.images + l); changed = true }
        for (s in sheets) if (s.changed) {
            val out = ArrayList<Node>()
            s.tops.forEach { t -> t.each { i -> out += i.source ?: i.node.copy().also { i.source = it } } }
            s.page = s.page.copy(nodes = out); s.changed = false
        }
        val pages = sheets.map { it.page }
        if (changed) {
            doc = doc.copy(pages = pages, styles = stylesNow, varModes = modesNow, colorVars = varsNow, pluginData = LinkedHashMap(written))
            if (varsNow.isNotEmpty()) doc = doc.copy(pages = doc.pages.map { p -> val l = p.nodes.withVariables(modesNow, varsNow); if (l === p.nodes) p else p.copy(nodes = l) }).also { d ->
                // (colours of tied paints follow their variables: the likeness here takes the same)
                for ((s, p) in sheets.zip(d.pages)) if (s.page !== p) { if (s.open) for (n in p.nodes) items[n.id]?.let { if (it.source !== n) { it.source = n; it.node = n.copy() } }; s.page = p }
            }
            changed = false
        }
        return doc
    }

    /** The layers of the page [i] is on. */
    fun nodesOf(i: Item): List<Node> = i.sheet.list()

    /** The design for something that goes on beside the plugin: no layer is shared with what comes after. */
    fun snapshotApart(): Document { val d = Document(doc.id, doc.name, sheets.map { s -> if (s.open) s.page.copy(nodes = s.list()) else s.page }, images = doc.images + later, styles = stylesNow, varModes = modesNow, colorVars = varsNow); return d.copy(pages = d.pages.map { p -> p.copy(nodes = p.nodes.map { it.copy() }) }) }

    /** Pictures that came from the network, on another thread: they join the file with the next change. */
    private var later: Map<String, String> = emptyMap()

    /** The person has changed the design meanwhile (or the editor has put something in order). Null: nothing new. */
    fun catchUp(now: Document): Pair<News, Boolean>? {
        if (now === doc) return null
        val news = News()
        val old = sheets.associateBy { it.page.id }
        val more = now.styles !== doc.styles || now.colorVars !== doc.colorVars || now.varModes !== doc.varModes
        if (now.pages.map { it.id } != sheets.map { it.page.id } || now.pages.zip(sheets).any { (a, b) -> a.name != b.page.name || a.background != b.page.background || a.flows != b.page.flows }) news.pages = true
        sheets = now.pages.map { p ->
            val s = old[p.id] ?: return@map Sheet(p)
            if (s.page !== p) { val nodes = p.nodes; if (s.open && nodes !== s.page.nodes) adopt(s, nodes, news, true); s.page = p }
            s
        }
        doc = now; stylesNow = now.styles; modesNow = now.varModes; varsNow = now.colorVars
        written.clear(); written.putAll(now.pluginData)
        return news to more
    }

    // ---------------------------------------------------------------- things done at once

    var pageNow: String = design.pages.first().id

    /** One of the editor's own actions, on this copy of the design. */
    private fun <T> editor(page: String, news: News, f: EditorState.() -> T): T {
        // (in a snapshot of its own, never applied: the editor's states belong to the main thread, and what is written into any of them
        // from here at the same moment could leave the screen with an old value)
        val apart = androidx.compose.runtime.snapshots.Snapshot.takeMutableSnapshot()
        val (r, d) = try {
            apart.enter { val e = EditorState(snapshot()); e.measurer = measurer; e.quiet = true; e.pageId = page; val r = e.f(); r to e.document }
        } finally { apart.dispose() }
        val more = d.pages.map { it.id } != sheets.map { it.page.id }
        val old = sheets.associateBy { it.page.id }
        sheets = d.pages.map { p -> val s = old[p.id] ?: Sheet(p); if (s.page.nodes !== p.nodes) { open(s); adopt(s, p.nodes, news, false) }; s.page = p.copy(nodes = s.page.nodes); s }
        if (more) news.pages = true
        if (d.images !== doc.images) doc = doc.copy(images = d.images)
        return r
    }

    fun act(text: String): String {
        val o = Json.parseToJsonElement(text) as JsonObject
        val news = News()
        val v: Any? = run {
            val id = o.s("id").orEmpty()
            when (o.s("k")) {
                "resize" -> { resize(item(id), o.f("w") ?: 1f, o.f("h") ?: 1f, news); null }
                "rotate" -> { val i = item(id); disturbed(i); val n = i.node; val ids = HashSet<String>(); i.each { ids += it.id }; put(i, i.list().rotateSubtree(ids, Offset(n.x, n.y), -(o.f("v") ?: 0f))); null }
                "rescale" -> { rescale(item(id), o.f("v") ?: 1f); null }
                "clone" -> clone(item(id), sheet(o.s("page") ?: pageNow), news)
                "component" -> component(item(id), news)
                "instance" -> instance(item(id), sheet(o.s("page") ?: pageNow), news)
                "combine" -> { val ids = o["ids"].arr().mapNotNull { it.str() }; val s = item(ids[0]).sheet; editor(s.page.id, news) { combineAsVariants(ids); selection.firstOrNull() } }
                "detach" -> { val i = item(id); editor(i.sheet.page.id, news) { detachInstance(id) }; null }
                "reset" -> { val i = item(id); editor(i.sheet.page.id, news) { resetInstance(id) }; null }
                "swap" -> { swap(item(id), item(o.s("to").orEmpty()), news); null }
                "setProps" -> setProps(item(id), o["values"].obj() ?: JsonObject(emptyMap()), news)
                "addProp" -> addProp(item(id), o)
                "editProp" -> editProp(item(id), o)
                "deleteProp" -> { val i = item(id); val p = o.s("name").orEmpty().substringAfterLast('#'); disturbed(i); i.each { k -> set(k, k.node.let { n -> n.copy(componentProps = n.componentProps.filter { it.id != p }, propText = n.propText.takeIf { it != p }, propVisible = n.propVisible.takeIf { it != p }, propSwap = n.propSwap.takeIf { it != p }) }) }; null }
                "bool" -> bool(o["ids"].arr().mapNotNull { it.str() }, o.s("op").orEmpty(), news)
                "flatten" -> flatten(o["ids"].arr().mapNotNull { it.str() }, news)
                "outlineStroke" -> outlineStroke(item(id), news)
                "draw" -> draw(item(id), o)
                "svg" -> svg(o.s("svg").orEmpty(), sheet(o.s("page") ?: pageNow), news)
                "page" -> { sheet(id); pageNow = id; null }
                "newPage" -> { val n = sheets.size + 1; val p = Page(newId(), "Page $n"); sheets = sheets + Sheet(p).also { it.open = true; it.told = false }; changed = true; news.pages = true; p.id }
                "namePage" -> { sheets.first { it.page.id == id }.let { it.page = it.page.copy(name = o.s("v").orEmpty()) }; changed = true; null }
                "removePage" -> { sheets = sheets.filter { it.page.id != id }; changed = true; news.pages = true; null }
                "movePage" -> { val s = sheets.first { it.page.id == id }; sheets = (sheets - s).toMutableList().apply { add((o.f("at") ?: 0f).toInt().coerceIn(0, size), s) }; changed = true; news.pages = true; null }
                "clonePage" -> { val s = sheet(id); val ids = HashMap<String, String>(); val list = s.list(); for (n in list) ids[n.id] = newId(); val p = s.page.copy(id = newId(), name = s.page.name, nodes = list.map { it.copy(id = ids.getValue(it.id), parentId = it.parentId?.let { k -> ids[k] }) }, flows = emptyList(), variantOf = null); sheets = sheets + Sheet(p); changed = true; news.pages = true; p.id }
                "background" -> { sheets.first { it.page.id == id }.let { it.page = it.page.copy(background = o["v"].obj()?.let { c -> colorOf(c) } ?: 0L) }; changed = true; news.pages = true; null }
                "flows" -> { sheets.first { it.page.id == id }.let { s -> s.page = s.page.copy(flows = o["v"].arr().mapNotNull { it.obj() }.mapNotNull { f -> Flow(newId(), f.s("name") ?: "Flow", f.s("nodeId") ?: return@mapNotNull null) }) }; changed = true; news.pages = true; null }
                "undo" -> null
                else -> throw Refusal("Unknown action ${o.s("k")}")
            }
        }
        settle(news)
        return Say(256).obj { news.write(this); when (v) { is String -> put("v", v); is Boolean -> put("v", v); else -> put("v", null as String?) } }.toString()
    }

    /** The layers of [i]'s branch as they are in [list] now. */
    private fun put(i: Item, list: List<Node>) { for (n in list) items[n.id]?.let { set(it, n) }; unlaid += i.part() }

    private fun resize(i: Item, w: Float, h: Float, news: News) {
        disturbed(i)
        val old = i.node; val list = i.list()
        if (i.isGroup) {
            val ids = list.mapTo(HashSet()) { it.id }
            put(i, list.scaleKeepingFixed(ids, Rect(old.x, old.y, old.x + old.w, old.y + old.h), Rect(old.x, old.y, old.x + w, old.y + h)).map { if (it.id == i.id) it.copy(w = w, h = h) else it })
            return
        }
        if (old.mainId != null || old.libKey != null) {
            val c = old.center()
            val box = if (old.rotation == 0f) Rect(old.x, old.y, old.x + w, old.y + h) else Rect(c.x - w / 2f, c.y - h / 2f, c.x + w / 2f, c.y + h / 2f)
            val root = listOf(old.copy(parentId = null)) + list.drop(1)
            put(i, root.resizeComponent(i.id, box).map { if (it.id == i.id) it.copy(parentId = old.parentId) else it }); return
        }
        val flat = old.rotation
        val m = old.stand()
        // The rules children are held by know only layers that stand straight
        val ids = list.mapTo(HashSet()) { it.id }
        val up = if (flat == 0f) list else list.rotateSubtree(ids, Offset(m.e.toFloat(), m.f.toFloat()), -flat)
        val a = up.first(); val b = a.copy(w = w, h = h)
        var out = up.map { if (it.id == i.id) b else it }.keptBy(a, b)
        if (flat != 0f) out = out.rotateSubtree(ids, Offset(m.e.toFloat(), m.f.toFloat()), flat)
        put(i, out)
    }

    private fun rescale(i: Item, k: Float) {
        disturbed(i)
        val n = i.node; val a = n.stand()
        val old = Rect(0f, 0f, 1000f, 1000f); val new = Rect(0f, 0f, 1000f * k, 1000f * k)
        val list = i.list().map { it.scaledContent(old, new) }
        // The corner stays where it was
        val b = list.first().stand(); val dx = (a.e - b.e).toFloat(); val dy = (a.f - b.f).toFloat()
        put(i, list.map { it.copy(x = it.x + dx, y = it.y + dy) })
    }

    private fun clone(i: Item, s: Sheet, news: News): String {
        val list = i.list(); val ids = HashMap<String, String>(list.size * 2)
        for (n in list) ids[n.id] = newId()
        locate(i)
        val roots = insert(list.map { n -> n.copy(id = ids.getValue(n.id), parentId = n.parentId?.let { ids[it] }, part = if (n.id == i.id) null else n.part, liveOf = n.liveOf?.let { ids[it] ?: it }) }, null, s, news)
        for ((a, b) in ids) written[a]?.let { written[b] = it }
        val r = roots[0]
        // On the page, at the numbers the original has where it is
        stand(r, i.x, i.y, i.turn, r.node.wide(), r.node.high())
        return r.id
    }

    private fun component(i: Item, news: News): String {
        disturbed(i)
        if (i.node.isComponent) return i.id
        if (i.node.mainId != null) throw Refusal("in createComponentFromNode: Cannot create a component from an instance")
        if (i.node.type == NodeType.FRAME) { set(i, i.node.copy(isComponent = true)); news.row(i); return i.id }
        val n = i.node; val at = (i.parent?.kids ?: i.sheet.tops).indexOf(i)
        val f = Node(newId(), NodeType.FRAME, n.name, i.parent?.id, n.x, n.y, n.w, n.h, clip = false, isComponent = true, constraintH = n.constraintH, constraintV = n.constraintV)
        val new = insert(listOf(f), i.parent, i.sheet, news, at)[0]
        (i.parent?.kids ?: i.sheet.tops).remove(i); i.parent = new; new.kids += i
        set(i, i.node.copy(parentId = new.id))
        news.kids(new, i.sheet)
        return new.id
    }

    private fun instance(main: Item, s: Sheet, news: News): String {
        val m = if (main.node.isComponentSet) main.kids.first { it.node.isComponent } else main
        settle(news)
        val built = instanceBuild(m.list(), newId(), Offset.Zero, null, ::fit)
        return insert(built, null, s, news)[0].id
    }

    private fun swap(i: Item, to: Item, news: News) {
        val old = i.node.mainId?.let(::subOf) ?: throw Refusal("in swapComponent: The main component is gone")
        val fresh = subOf(to.id) ?: throw Refusal("in swapComponent: Expected a component")
        if (old[0].id == fresh[0].id) return
        disturbed(i)
        val list = i.list(); val root = list[0]
        val built = (listOf(root.copy(parentId = null)) + list.drop(1)).rebuildInstance(i.id, old, fresh, ::fit, ::subOf).map { if (it.id == i.id) it.copy(parentId = root.parentId, mainId = fresh[0].id) else it }
        adoptUnder(i, built, news); instancesOf = null
        unlaid += i.part()
    }

    // ---------------------------------------------------------------- properties of components

    private fun owner(main: Item): Item = main.parent?.takeIf { it.node.isComponentSet } ?: main

    fun defs(id: String): String {
        val o = item(id); val list = o.list()
        return Say().obj {
            if (o.node.isComponentSet) for ((k, v) in variantAxes(o.kids.map { it.node }.filter { it.isComponent })) obj(k) { put("type", "VARIANT"); put("defaultValue", v.firstOrNull()); list("variantOptions") { v.forEach { put(null, it) } } }
            for (p in o.node.componentProps) obj("${p.name}#${p.id}") {
                val tied = list.firstOrNull { it.propText == p.id || it.propVisible == p.id || it.propSwap == p.id }
                when (p.type) {
                    CompPropType.TEXT -> { put("type", "TEXT"); put("defaultValue", tied?.text ?: propDefaults[p.id].str().orEmpty()) }
                    CompPropType.BOOLEAN -> { put("type", "BOOLEAN"); put("defaultValue", tied?.visible ?: propDefaults[p.id].yes() ?: true) }
                    CompPropType.SWAP -> { put("type", "INSTANCE_SWAP"); put("defaultValue", tied?.mainId ?: propDefaults[p.id].str().orEmpty()); list("preferredValues") {} }
                }
            }
        }.toString()
    }

    fun values(id: String): String {
        val i = item(id); val main = i.node.mainId?.let { runCatching { item(it) }.getOrNull() }
        return Say().obj {
            if (main == null) return@obj
            val o = owner(main); val list = i.list()
            if (o !== main) for ((k, v) in variantProps(main.node.name)) obj(k) { put("type", "VARIANT"); put("value", v); obj("boundVariables") {} }
            for (p in o.node.componentProps) obj("${p.name}#${p.id}") {
                val v = list.currentPropValue(i.node, p)
                when (p.type) { CompPropType.TEXT -> { put("type", "TEXT"); put("value", v.orEmpty()) }; CompPropType.BOOLEAN -> { put("type", "BOOLEAN"); put("value", v != "false") }; CompPropType.SWAP -> { put("type", "INSTANCE_SWAP"); put("value", v.orEmpty()); list("preferredValues") {} } }
                obj("boundVariables") {}
            }
        }.toString()
    }

    private fun setProps(i: Item, v: JsonObject, news: News): String? {
        for ((k, x) in v) {
            if ('#' in k) editor(i.sheet.page.id, news) { setInstanceProp(i.id, k.substringAfterLast('#'), x.str().orEmpty()) }
            else {
                val main = i.node.mainId?.let { runCatching { item(it) }.getOrNull() } ?: return "The main component is gone"
                val want = x.str().orEmpty()
                if (owner(main).kids.none { variantProps(it.node.name)[k] == want }) return "Unable to find a variant with those property values"
                editor(i.sheet.page.id, news) { setVariant(i.id, k, want) }
            }
        }
        return null
    }

    private fun addProp(i: Item, o: JsonObject): String {
        val name = o.s("name").orEmpty().substringBefore('#')
        val type = when (o.s("type")) { "TEXT" -> CompPropType.TEXT; "BOOLEAN" -> CompPropType.BOOLEAN; "INSTANCE_SWAP" -> CompPropType.SWAP; "VARIANT" -> null; else -> throw Refusal("in addComponentProperty: Noderaft has no properties of type ${o.s("type")}") }
        if (type == null) {
            val v = o["value"].str().orEmpty(); disturbed(i)
            for (k in i.kids) if (k.node.isComponent) set(k, k.node.copy(name = variantName(LinkedHashMap(variantProps(k.node.name)).apply { put(name, v) })))
            return name
        }
        val p = CompProp(newId(), name, type)
        disturbed(i); set(i, i.node.copy(componentProps = i.node.componentProps + p))
        propNames[p.id] = name; o["value"]?.let { propDefaults[p.id] = it }
        return "$name#${p.id}"
    }

    private fun editProp(i: Item, o: JsonObject): String {
        val old = o.s("name").orEmpty(); val to = o.s("to")
        disturbed(i)
        if ('#' !in old) { if (to != null) for (k in i.kids) if (k.node.isComponent) set(k, k.node.copy(name = variantName(variantProps(k.node.name).entries.associateTo(LinkedHashMap()) { (a, b) -> (if (a == old) to else a) to b }))); return to ?: old }
        val id = old.substringAfterLast('#')
        if (to != null) { set(i, i.node.copy(componentProps = i.node.componentProps.map { if (it.id == id) it.copy(name = to.substringBefore('#')) else it })); propNames[id] = to.substringBefore('#') }
        o["value"]?.takeIf { it.str() != null }?.let { v -> propDefaults[id] = v; i.each { k -> if (k.node.propText == id && k.node.type == NodeType.TEXT) set(k, k.node.copy(text = v.str().orEmpty(), spans = emptyList())); if (k.node.propVisible == id) set(k, k.node.copy(visible = v.yes() != false)) } }
        return "${propNames[id]}#$id"
    }

    fun instances(id: String): String = Say().list { for (s in sheets) { val l = if (s.open) s.list() else s.page.nodes; for (n in l) if (n.mainId == id) put(null, n.id) } }.toString()

    // ---------------------------------------------------------------- outlines

    private fun world(n: Node): Path {
        val p = Path().apply { addPath(n.outline()) }
        if (n.rotation != 0f) { val c = n.center(); p.transform(androidx.compose.ui.graphics.Matrix().apply { translate(c.x, c.y); rotateZ(n.rotation); translate(-c.x, -c.y) }) }
        return p
    }
    /** What a layer covers: its own shape, or for a group those of everything in it. */
    private fun covered(i: Item): Path {
        val n = i.node
        if (!i.isGroup) {
            if (n.type == NodeType.TEXT) return app.maket.editor.textShape(n, measurer) ?: world(n)
            return if ((n.type == NodeType.LINE || n.type == NodeType.PATH && !n.closed)) stroked(n) ?: world(n) else world(n)
        }
        var out = Path()
        for (k in i.kids) if (k.node.visible) { val r = Path(); r.op(out, covered(k), PathOperation.Union); out = r }
        return out
    }
    /** What the layer's line covers. */
    private fun stroked(n: Node): Path? {
        val s = n.strokes.firstOrNull { it.visible && it.width > 0f } ?: return null
        val open = n.type == NodeType.LINE || n.type == NodeType.PATH && !n.closed
        val shape = if (n.type == NodeType.TEXT) app.maket.editor.textShape(n, measurer) ?: return null else world(n)
        val ring = app.maket.platform.strokeOutline(shape, if (open || s.align == 0) s.width else s.width * 2f, s.effectiveCap(open), s.effectiveJoin(open)) ?: return null
        return Path().also { it.op(ring, if (open || s.align == 0) Path() else shape, if (open || s.align == 0) PathOperation.Union else if (s.align == 1) PathOperation.Intersect else PathOperation.Difference) }
    }

    private fun ordered(ids: List<String>): List<Item> { val all = ids.map(::item); val s = all[0].sheet; val at = HashMap<Item, Int>(); var k = 0; s.tops.forEach { t -> t.each { at[it] = k++ } }; return all.sortedBy { at[it] ?: 0 } }

    /** A shape in place of [from]: of the look of the lowest of them, where the topmost was. */
    private fun shape(p: Path, name: String, from: List<Item>, look: Node, news: News): String {
        val b = p.getBounds()
        val top = from.last(); val parent = top.parent; val at = (parent?.kids ?: top.sheet.tops).indexOf(top)
        val empty = b.isEmpty && b.width <= 0f && b.height <= 0f
        val n = Node(
            newId(), NodeType.PATH, name, parent?.id, b.left, b.top, max(b.width, 0.01f), max(b.height, 0.01f), segs = if (empty) emptyList() else p.toSegs(Offset(b.left, b.top)), closed = true,
            evenOdd = p.fillType == androidx.compose.ui.graphics.PathFillType.EvenOdd, fills = look.fills, strokes = look.strokes.map { it.copy(sides = emptyList()) }, effects = look.effects, shadow = look.shadow, opacity = look.opacity, blend = look.blend,
        )
        val i = insert(listOf(n), parent, top.sheet, news, at + 1)[0]
        from.forEach { if (items[it.id] === it) drop(it, news) }
        news.kids(parent, i.sheet); from.forEach { f -> f.parent?.let { if (items[it.id] === it) news.kids(it, it.sheet) } ?: news.kids(null, f.sheet) }
        // A group whose layers have all gone into the shape is no more
        for (f in from) { var g = f.parent; while (g != null && g.isGroup && g.kids.isEmpty() && items[g.id] === g) { val up = g.parent; drop(g, news); news.kids(up, g.sheet); g = up } }
        return i.id
    }

    private fun bool(ids: List<String>, op: String, news: News): String {
        val list = ordered(ids)
        val how = when (op) { "UNION" -> PathOperation.Union; "SUBTRACT" -> PathOperation.Difference; "INTERSECT" -> PathOperation.Intersect; else -> PathOperation.Xor }
        var p = covered(list[0])
        for (i in list.drop(1)) { val r = Path(); r.op(p, covered(i), how); p = r }
        val look = list.first().let { f -> if (f.isGroup) f.list().firstOrNull { it.fills.isNotEmpty() } ?: f.node else f.node }
        return shape(p, op.lowercase().replaceFirstChar { it.uppercase() }, list, look, news)
    }

    private fun flatten(ids: List<String>, news: News): String {
        val list = ordered(ids)
        val one = list.singleOrNull()
        if (one != null && one.node.type == NodeType.PATH) return one.id
        var p = Path(); var first = true
        for (i in list) i.each { k -> if (!k.isGroup && k.node.visible && !(k.node.type == NodeType.FRAME && k.node.fills.none { it.visible })) { if (first) { p = Path().apply { addPath(if (k.node.type == NodeType.TEXT) covered(k) else world(k.node)) }; first = false } else { val r = Path(); r.op(p, covered(k), PathOperation.Union); p = r } } }
        val look = list.flatMap { it.list() }.firstOrNull { it.type != NodeType.GROUP && (it.fills.any { f -> f.visible } || it.strokes.any { s -> s.visible }) } ?: list[0].node
        return shape(p, if (one != null) one.node.name else "Vector", list, look, news)
    }

    private fun outlineStroke(i: Item, news: News): String? {
        val p = stroked(i.node.copy(strokes = i.node.strokes.map { it.copy(sides = emptyList()) })) ?: return null
        val s = i.node.strokes.first { it.visible && it.width > 0f }
        val b = p.getBounds()
        val n = Node(newId(), NodeType.PATH, i.node.name, i.parent?.id, b.left, b.top, max(b.width, 0.01f), max(b.height, 0.01f), segs = p.toSegs(Offset(b.left, b.top)), closed = true, evenOdd = p.fillType == androidx.compose.ui.graphics.PathFillType.EvenOdd, fills = listOf(s.paint?.takeIf { it.type != app.maket.model.FillType.SOLID } ?: Fill(s.color, varId = s.varId)))
        return insert(listOf(n), i.parent, i.sheet, news, (i.parent?.kids ?: i.sheet.tops).indexOf(i) + 1)[0].id
    }

    fun outline(id: String): String { val n = item(id).node; return ways(if (n.type == NodeType.TEXT) covered(item(id)).toSegs(Offset(n.x, n.y)) else n.copy(rotation = 0f).outline().toSegs(Offset(n.x, n.y)), n.evenOdd) }
    fun strokeOutline(id: String): String { val n = item(id).node.copy(rotation = 0f); return ways(stroked(n)?.toSegs(Offset(n.x, n.y)).orEmpty(), false) }
    private fun ways(s: List<Seg>, odd: Boolean) = Say().list { if (s.isNotEmpty()) obj { put("windingRule", if (odd) "EVENODD" else "NONZERO"); put("data", s.trimmed().words()) } }.toString()

    /** A drawing the way plugins take one to pieces: as paths and as points with lines between them. */
    fun vector(id: String): String {
        val n = item(id).node; val segs = n.drawn(); val filled = n.closed && segs.any { it.k == 4 }
        return Say().obj {
            list("paths") { if (segs.isNotEmpty()) obj { put("windingRule", if (!filled) "NONE" else if (n.evenOdd) "EVENODD" else "NONZERO"); put("data", segs.words()) } }
            obj("network") {
                val at = ArrayList<FloatArray>(); val lines = ArrayList<Pair<IntArray, FloatArray>>(); val loops = ArrayList<List<Int>>(); var loop = ArrayList<Int>(); var start = -1; var cur = -1
                fun point(x: Float, y: Float): Int { at += floatArrayOf(x, y); return at.size - 1 }
                fun line(a: Int, b: Int, t: FloatArray) { loop += lines.size; lines += intArrayOf(a, b) to t }
                for (s in segs) when (s.k) {
                    0 -> { loop = ArrayList(); start = point(s.p[0], s.p[1]); cur = start }
                    4 -> if (cur >= 0) { val a = at[cur]; val b = at[start]; if (cur != start) { if (abs(a[0] - b[0]) < 0.001f && abs(a[1] - b[1]) < 0.001f && lines.isNotEmpty() && lines.last().first[1] == cur && cur == at.size - 1) { lines.last().first[1] = start; at.removeAt(cur) } else line(cur, start, FloatArray(4)) }; if (loop.isNotEmpty()) loops += loop; loop = ArrayList(); cur = start }
                    else -> {
                        if (cur < 0) { start = point(0f, 0f); cur = start }
                        val p = s.p; val x = p[p.size - 2]; val y = p[p.size - 1]; val a = at[cur]; val e = point(x, y)
                        line(cur, e, when (s.k) { 2 -> floatArrayOf((p[0] - a[0]) * 2 / 3, (p[1] - a[1]) * 2 / 3, (p[0] - x) * 2 / 3, (p[1] - y) * 2 / 3); 3 -> floatArrayOf(p[0] - a[0], p[1] - a[1], p[2] - x, p[3] - y); else -> FloatArray(4) })
                        cur = e
                    }
                }
                list("vertices") { for (p in at) obj { put("x", tidy(p[0].toDouble())); put("y", tidy(p[1].toDouble())) } }
                list("segments") { for ((e, t) in lines) obj { put("start", e[0]); put("end", e[1]); obj("tangentStart") { put("x", tidy(t[0].toDouble())); put("y", tidy(t[1].toDouble())) }; obj("tangentEnd") { put("x", tidy(t[2].toDouble())); put("y", tidy(t[3].toDouble())) } } }
                list("regions") { if (filled && loops.isNotEmpty()) obj { put("windingRule", if (n.evenOdd) "EVENODD" else "NONZERO"); list("loops") { for (l in loops) list { l.forEach { put(null, it) } } } } }
            }
        }.toString()
    }

    private fun draw(i: Item, o: JsonObject): String? {
        disturbed(i)
        var closed = false; var odd = false
        val segs: List<Seg> = if ("paths" in o) o["paths"].arr().mapNotNull { it.obj() }.flatMap { p ->
            if (p.s("windingRule") != "NONE") closed = true; if (p.s("windingRule") == "EVENODD") odd = true
            val d = p.s("data").orEmpty()
            runCatching { androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath().toSegs(Offset.Zero) }.getOrNull() ?: return "Failed to parse the path: $d".take(200)
        } else {
            val net = o["network"].obj() ?: return "Expected an object"
            val v = net["vertices"].arr().mapNotNull { it.obj() }.map { (it.f("x") ?: 0f) to (it.f("y") ?: 0f) }
            val s = net["segments"].arr().mapNotNull { it.obj() }
            val regions = net["regions"].arr().mapNotNull { it.obj() }
            val out = ArrayList<Seg>()
            fun t(q: JsonObject, k: String) = q[k].obj().let { (it?.f("x") ?: 0f) to (it?.f("y") ?: 0f) }
            fun go(k: Int, back: Boolean): Boolean {
                val q = s.getOrNull(k) ?: return false; val a = v.getOrNull((q.f(if (back) "end" else "start") ?: -1f).toInt()) ?: return false; val b = v.getOrNull((q.f(if (back) "start" else "end") ?: -1f).toInt()) ?: return false
                val ta = t(q, if (back) "tangentEnd" else "tangentStart"); val tb = t(q, if (back) "tangentStart" else "tangentEnd")
                out += if (ta.first == 0f && ta.second == 0f && tb.first == 0f && tb.second == 0f) Seg(1, listOf(b.first, b.second)) else Seg(3, listOf(a.first + ta.first, a.second + ta.second, b.first + tb.first, b.second + tb.second, b.first, b.second))
                return true
            }
            fun ends(k: Int) = s[k].let { (it.f("start") ?: 0f).toInt() to (it.f("end") ?: 0f).toInt() }
            val used = BooleanArray(s.size)
            for (r in regions) { closed = true; if (r.s("windingRule") == "EVENODD") odd = true
                for (l in r["loops"].arr()) {
                    val ks = l.arr().mapNotNull { it.num()?.toInt() }.filter { it in s.indices }; if (ks.isEmpty()) continue
                    var cur = if (ks.size > 1) { val (a, b) = ends(ks[0]); val (c, d) = ends(ks[1]); if (b == c || b == d) a else b } else ends(ks[0]).first
                    v.getOrNull(cur)?.let { out += Seg(0, listOf(it.first, it.second)) }
                    for (k in ks) { val back = ends(k).first != cur; if (!go(k, back)) return "A segment points at a vertex that isn't there"; cur = if (back) ends(k).first else ends(k).second; used[k] = true }
                    out += Seg(4)
                } }
            // Lines that aren't the edge of anything filled
            for (k0 in s.indices) if (!used[k0]) {
                var k = k0; val first = ends(k).first; var cur = first
                v.getOrNull(cur)?.let { out += Seg(0, listOf(it.first, it.second)) } ?: return "A segment points at a vertex that isn't there"
                while (true) { used[k] = true; val back = ends(k).first != cur; if (!go(k, back)) return "A segment points at a vertex that isn't there"; cur = if (back) ends(k).first else ends(k).second; if (cur == first) { out += Seg(4); break }; k = s.indices.firstOrNull { !used[it] && (ends(it).first == cur || ends(it).second == cur) } ?: break }
            }
            out
        }
        val n = i.node
        // The box closes around the drawing; the drawing's own zero stays where it was
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        if (segs.isNotEmpty()) { val box = segs.path().getBounds(); l = box.left; t = box.top; r = box.right; b = box.bottom }
        if (l > r) { l = 0f; t = 0f; r = 0f; b = 0f }
        val m = n.stand()
        val moved = segs.map { s -> s.copy(p = s.p.mapIndexed { k, v -> v - if (k % 2 == 0) l else t }) }
        val at = m * Mat(1.0, 0.0, l.toDouble(), 0.0, 1.0, t.toDouble())
        set(i, n.copy(segs = moved, points = emptyList(), closed = closed, evenOdd = odd, w = max(r - l, 0.01f), h = max(b - t, 0.01f), cornerRadius = 0f, cornerRadii = emptyList()).let { it.stood(at, it.w, it.h) })
        return null
    }

    private fun List<Seg>.path(): Path = Path().apply { for (s in this@path) { val p = s.p; when (s.k) { 0 -> moveTo(p[0], p[1]); 1 -> lineTo(p[0], p[1]); 2 -> quadraticTo(p[0], p[1], p[2], p[3]); 3 -> cubicTo(p[0], p[1], p[2], p[3], p[4], p[5]); else -> close() } } }

    private fun svg(text: String, s: Sheet, news: News): String? {
        val r = app.maket.editor.importSvg(text, "SVG") ?: return null
        if (r.images.isNotEmpty()) { doc = doc.copy(images = doc.images + r.images); changed = true }
        val root = r.nodes.first { n -> r.nodes.none { it.id == n.parentId } }
        val nodes = r.nodes.map { it.copy(x = it.x - root.x, y = it.y - root.y) }
        return insert(nodes, null, s, news)[0].id
    }

    // ---------------------------------------------------------------- pictures, styles, variables

    /** Adds a picture to the file; returns the name plugins know it by. */
    fun image(bytes: ByteArray): String {
        val h = app.maket.figma.PictureHead.of(bytes)
        if (h.kind.isEmpty() && app.maket.platform.decodeImage(bytes) == null) return "!Image type is unsupported"
        val hash = app.maket.figma.sha1(bytes).joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
        val has = doc.images.keys.firstOrNull { it == hash || it == "fig-$hash" }
        if (has != null) return has
        doc = doc.copy(images = doc.images + (hash to kotlin.io.encoding.Base64.Default.encode(bytes))); changed = true
        return hash
    }
    fun imageLater(bytes: ByteArray): String {
        val h = app.maket.figma.PictureHead.of(bytes)
        if (h.kind.isEmpty() && app.maket.platform.decodeImage(bytes) == null) return "!Image type is unsupported"
        val hash = app.maket.figma.sha1(bytes).joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
        later = later + (hash to kotlin.io.encoding.Base64.Default.encode(bytes))
        return hash
    }
    fun hasImage(hash: String) = hash in doc.images || hash in later
    fun imageBytes(hash: String): ByteArray? = (doc.images[hash] ?: later[hash])?.let { runCatching { kotlin.io.encoding.Base64.Default.decode(it) }.getOrNull() }

    fun styles(): String {
        val more = written["styles"]?.let { runCatching { Json.parseToJsonElement(it) as JsonArray }.getOrNull() }.orEmpty().mapNotNull { it.obj() }.associateBy { it.s("id").orEmpty() }
        return Say().list {
            for (s in stylesNow) {
                val n = s.look; val x = more[s.id]
                if (n.type == NodeType.TEXT) obj {
                    put("id", s.id); put("type", "TEXT"); put("name", s.name); put("description", x?.s("description").orEmpty())
                    val t = Json.parseToJsonElement(Say().obj { with(shapes) { text(n.copy(text = "Ag", spans = emptyList())) } }.toString()).obj()!!
                    for ((k, v) in t["runs"].arr()[0].arr()[1].obj()!!) if (k != "fills") raw(k, v.toString())
                    put("paragraphSpacing", n.paragraphGap)
                } else {
                    val fx = n.effects.isNotEmpty() || n.shadow != null
                    if (n.fills.isNotEmpty() || !fx) obj { put("id", s.id); put("type", "PAINT"); put("name", s.name); put("description", x?.s("description").orEmpty()); with(shapes) { fills("paints", n) } }
                    if (fx) obj { put("id", if (n.fills.isNotEmpty()) s.id + ":e" else s.id); put("type", "EFFECT"); put("name", s.name); put("description", x?.s("description").orEmpty()); with(shapes) { effects("effects", n.effects) } }
                }
            }
            for (x in more.values) if (x.s("type") == "GRID") raw(null, x.toString())
        }.toString()
    }

    private fun styles(list: List<JsonElement>) {
        val old = stylesNow.associateBy { it.id }
        val out = LinkedHashMap<String, SavedStyle>()
        for (o in list.mapNotNull { it.obj() }) {
            val id = o.s("id") ?: continue; val name = o.s("name").orEmpty()
            when (o.s("type")) {
                "PAINT" -> { val was = old[id]?.look ?: Node(newId(), NodeType.RECT, name, w = 100f, h = 100f); out[id] = SavedStyle(id, name, was.copy(fills = o["paints"].arr().mapNotNull { p -> p.obj()?.let { shapes.paintOf(it, 100f, 100f) } })) }
                "EFFECT" -> { val real = id.removeSuffix(":e"); val was = out[real]?.look ?: old[real]?.look ?: Node(newId(), NodeType.RECT, name, w = 100f, h = 100f); out[real] = SavedStyle(real, name, was.copy(effects = shapes.effectsOf(o["effects"].arr(), was.effects, was.copy(type = NodeType.IMAGE)), shadow = null)) }
                "TEXT" -> {
                    val was = old[id]?.look ?: Node(newId(), NodeType.TEXT, name, text = "Ag", fills = listOf(Fill(0xFF000000L)))
                    val t = buildJsonObject { put("textAutoResize", "WIDTH_AND_HEIGHT"); put("characters", "Ag"); put("paragraphSpacing", o["paragraphSpacing"] ?: kotlinx.serialization.json.JsonNull)
                        put("runs", JsonArray(listOf(JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive(2), JsonObject(o.filterKeys { it in TYPE } + ("fills" to JsonArray(emptyList())))))))) }
                    out[id] = SavedStyle(id, name, shapes.change(was, t, null).copy(fills = was.fills))
                }
            }
        }
        stylesNow = out.values.toList(); changed = true
        val keep = list.mapNotNull { it.obj() }.filter { it.s("type") == "GRID" || !it.s("description").isNullOrEmpty() || it["data"].obj()?.isNotEmpty() == true }
        if (keep.isEmpty()) written.remove("styles") else written["styles"] = JsonArray(keep).toString()
    }

    /** One list of modes and colours is what this app keeps; more of them, and numbers and words, are written down beside it. */
    fun variables(): String {
        val kept = written["vars"]?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() }
        val known = varsNow.associateBy { it.id }
        return Say().obj {
            list("sets") {
                val sets = kept?.get("sets").arr().mapNotNull { it.obj() }
                for (s in sets) if (s.s("id") != "colors") raw(null, s.toString())
                if (varsNow.isNotEmpty() || modesNow.isNotEmpty() && sets.isEmpty()) if (sets.none { s -> s["modes"].arr().any { m -> m.obj()?.s("modeId") == modesNow.firstOrNull()?.id } }) obj { put("id", "colors"); put("name", "Colors"); list("modes") { for (m in modesNow) obj { put("modeId", m.id); put("name", m.name) } } }
            }
            list("vars") {
                val seen = HashSet<String>()
                val main = kept?.get("sets").arr().mapNotNull { it.obj() }.firstOrNull { s -> s["modes"].arr().any { m -> m.obj()?.s("modeId") == modesNow.firstOrNull()?.id } }?.s("id") ?: "colors"
                for (v in kept?.get("vars").arr().mapNotNull { it.obj() }) {
                    val id = v.s("id").orEmpty(); val c = known[id]
                    if (v.s("type") == "COLOR" && c == null && v.s("set") == main) continue
                    seen += id
                    if (c == null || v.s("set") != main) raw(null, v.toString())
                    else obj { put("id", id); put("name", c.name); put("set", main); put("type", "COLOR"); for (k in listOf("description", "scopes", "codeSyntax", "data")) v[k]?.let { raw(k, it.toString()) }
                        obj("values") { for (m in modesNow) { val a = v["values"].obj()?.get(m.id).obj()?.takeIf { it.s("type") == "VARIABLE_ALIAS" }; if (a != null) raw(m.id, a.toString()) else (c.values[m.id] ?: c.values.values.firstOrNull())?.let { color(m.id, it, true) } } } }
                }
                for (c in varsNow) if (c.id !in seen) obj { put("id", c.id); put("name", c.name); put("set", main); put("type", "COLOR"); obj("values") { for (m in modesNow) (c.values[m.id] ?: c.values.values.firstOrNull())?.let { color(m.id, it, true) } } }
            }
        }.toString()
    }

    private fun variables(o: JsonObject) {
        val sets = o["sets"].arr().mapNotNull { it.obj() }; val vars = o["vars"].arr().mapNotNull { it.obj() }; val byId = vars.associateBy { it.s("id").orEmpty() }
        val colours = vars.filter { it.s("type") == "COLOR" }.groupingBy { it.s("set") }.eachCount()
        // The design has the modes of one set: those it had already, or of the set with several looks and the most colours
        val main = sets.firstOrNull { s -> doc.varModes.any { d -> s["modes"].arr().any { it.obj()?.s("modeId") == d.id } } } ?: sets.maxWithOrNull(compareBy({ (colours[it.s("id")] ?: 0) > 0 }, { it["modes"].arr().size > 1 }, { colours[it.s("id")] ?: 0 }))
        val modes = main?.get("modes").arr().mapNotNull { it.obj() }.map { VarMode(it.s("modeId").orEmpty(), it.s("name").orEmpty()) }
        fun first(set: String?) = sets.firstOrNull { it.s("id") == set }?.get("modes").arr().firstOrNull().obj()?.s("modeId")
        fun value(v: JsonObject, mode: String, deep: Int = 0): Long? {
            val x = v["values"].obj()?.let { it[mode] ?: it[first(v.s("set")).orEmpty()] ?: it.values.firstOrNull() }.obj() ?: return null
            return if (x.s("type") == "VARIABLE_ALIAS") { if (deep > 12) null else byId[x.s("id").orEmpty()]?.let { value(it, mode, deep + 1) } } else colorOf(x)
        }
        modesNow = modes
        varsNow = vars.filter { it.s("type") == "COLOR" }.map { v -> ColorVar(v.s("id").orEmpty(), v.s("name").orEmpty(), 
            // (a colour of another set keeps the looks of its own, too: a frame may be put into one of them)
            (modes.map { it.id } + if (v.s("set") == main?.s("id")) emptyList() else sets.firstOrNull { it.s("id") == v.s("set") }?.get("modes").arr().mapNotNull { it.obj()?.s("modeId") }).mapNotNull { m -> value(v, m)?.let { m to it } }.toMap()) }
        if (sets.isEmpty()) written.remove("vars") else written["vars"] = o.toString()
        changed = true
    }

    private companion object { val TYPE = setOf("fontName", "fontSize", "letterSpacing", "lineHeight", "textCase", "textDecoration") }
}
