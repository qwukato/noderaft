// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

import app.maket.model.AutoLayout
import app.maket.model.ColorVar
import app.maket.model.CompProp
import app.maket.model.CompPropType
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.Flow
import app.maket.model.FontKind
import app.maket.model.GradientStop
import app.maket.model.ImageAdjust
import app.maket.model.ImageScale
import app.maket.model.LayerBlend
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.OverlayPos
import app.maket.model.OverlaySettings
import app.maket.model.Page
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.ProtoDir
import app.maket.model.ProtoEasing
import app.maket.model.ProtoTrigger
import app.maket.model.Pt
import app.maket.model.Reaction
import app.maket.model.SavedStyle
import app.maket.model.Seg
import app.maket.model.SizeLimits
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.TextSpan
import app.maket.model.VarMode
import app.maket.model.applyAutoLayout
import app.maket.model.center
import app.maket.model.newId
import kotlin.io.encoding.Base64
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where something is: Figma's own six numbers. */
internal class Mat(val a: Double, val c: Double, val e: Double, val b: Double, val d: Double, val f: Double) {
    fun x(px: Double, py: Double) = a * px + c * py + e
    fun y(px: Double, py: Double) = b * px + d * py + f
    operator fun times(o: Mat) = Mat(a * o.a + c * o.b, a * o.c + c * o.d, a * o.e + c * o.f + e, b * o.a + d * o.b, b * o.c + d * o.d, b * o.e + d * o.f + f)
    val det get() = a * d - b * c
    fun inverse(): Mat? { val k = det; if (abs(k) < 1e-12) return null; return Mat(d / k, -c / k, (c * f - d * e) / k, -b / k, a / k, (b * e - a * f) / k) }
    companion object {
        val One = Mat(1.0, 0.0, 0.0, 0.0, 1.0, 0.0)
        fun of(r: Fields?): Mat = if (r == null) One else Mat(
            (r.num("m00") ?: 1f).toDouble(), (r.num("m01") ?: 0f).toDouble(), (r.num("m02") ?: 0f).toDouble(),
            (r.num("m10") ?: 0f).toDouble(), (r.num("m11") ?: 1f).toDouble(), (r.num("m12") ?: 0f).toDouble(),
        )
    }
}

/** Turns a Figma file into a design of this app: pages, layers, components with their instances, colours, styles, prototype. */
class FigmaRead(private val file: FigmaFile) {
    private fun Fields.id(name: String = "guid"): String? = rec(name)?.let { g -> "${g.int("sessionID")}:${g.int("localID")}" }?.takeIf { it != "4294967295:4294967295" && it != "-1:-1" }

    private val byGuid = HashMap<String, Fields>(file.records.size * 2)
    private val kids = HashMap<String, MutableList<Fields>>()
    /** Styles and variables from libraries, by the key they are known under there. */
    private val byKey = HashMap<String, Fields>()

    init {
        for (r in file.records) {
            if (r.str("phase") == "REMOVED") continue
            val id = r.id() ?: continue
            byGuid[id] = r
            r.rec("parentIndex")?.id()?.let { kids.getOrPut(it) { ArrayList() } += r }
            r.str("key")?.takeIf { it.isNotEmpty() }?.let { byKey[it] = r }
        }
        // Brothers stand in the order of their positions, compared as they are written
        for (l in kids.values) l.sortWith(compareBy { it.rec("parentIndex")?.str("position").orEmpty() })
    }

    /** Layers of the file → layers made here; what is inside instances isn't in it. */
    private val made = HashMap<String, String>()
    private val usedImages = LinkedHashSet<String>()
    /** Font families the texts are set in. */
    val families = LinkedHashSet<String>()

    // ------------------------------------------------------------------ what is what

    /** A record, or the one in a library the name stands for. */
    private fun Fields.target(): Fields? = id()?.let { byGuid[it] } ?: rec("assetRef")?.str("key")?.let { byKey[it] }

    /** A shared style of the layer: what it says stands over what the layer has written down of its own. */
    private fun Fields.style(name: String, old: String): Fields? {
        val s = rec(name)
        if (s != null) return s.target()
        return id(old)?.let { byGuid[it] }
    }

    // ---- variables

    private class Collection(val id: String, val modes: List<Pair<String, String>>)
    private val collections = LinkedHashMap<String, Collection>()
    /** The collection whose modes become the file's: this app keeps one list of them. */
    private var main: Collection? = null

    private fun readCollections() {
        for (r in file.records) if (r.str("type") == "VARIABLE_SET" && r.str("phase") != "REMOVED") {
            val id = r.id() ?: continue
            val modes = r.list("variableSetModes").sortedBy { it.str("sortPosition").orEmpty() }.mapNotNull { m -> m.id("id")?.let { it to (m.str("name") ?: "Mode") } }
            if (modes.isNotEmpty()) collections[id] = Collection(id, modes)
        }
        val colours = file.records.filter { it.str("type") == "VARIABLE" && it.str("variableResolvedType") == "COLOR" }.groupingBy { setOf(it) }.eachCount()
        main = collections.values.maxWithOrNull(compareBy<Collection> { it.modes.size.coerceAtMost(8) > 1 }.thenBy { colours[it.id] ?: 0 })
    }

    private fun setOf(variable: Fields): String? = variable.rec("variableSetID")?.let { s -> s.id() ?: s.rec("assetRef")?.str("key")?.let { byKey[it]?.id() } }

    /** A variable's value in the mode [mode] of the main collection (others: their first one), through whatever it refers to. */
    private fun value(variable: Fields, mode: String?, depth: Int = 0): Any? {
        if (depth > 12) return null
        val set = setOf(variable)?.let { collections[it] }
        val entries = variable.rec("variableDataValues")?.list("entries").orEmpty()
        val want = if (set != null && set === main && mode != null) mode else set?.modes?.firstOrNull()?.first
        val data = (entries.firstOrNull { it.id("modeID") == want } ?: entries.firstOrNull())?.rec("variableData")
        return data?.let { value(it, mode, depth) { it.rec("alias")?.target() } }
    }

    private fun value(data: Fields, mode: String?, depth: Int, alias: (Fields) -> Fields?): Any? {
        val v = data.rec("value") ?: return null
        alias(v)?.let { return value(it, mode, depth + 1) }
        return v.rec("colorValue") ?: v.num("floatValue") ?: v.str("textValue") ?: v.flag("boolValue")
    }

    private fun color(c: Fields?, opacity: Float = 1f): Long {
        if (c == null) return 0xFF000000L
        fun ch(n: String, or: Float = 0f) = ((c.num(n) ?: or).coerceIn(0f, 1f) * 255f).roundToInt().toLong()
        val a = ((c.num("a") ?: 1f) * opacity).coerceIn(0f, 1f)
        return ((a * 255f).roundToInt().toLong() shl 24) or (ch("r") shl 16) or (ch("g") shl 8) or ch("b")
    }

    /** The number a variable gives a field of the layer, when one is tied to it. */
    private fun Fields.tied(field: String, mode: String?): Float? {
        val e = rec("variableConsumptionMap")?.list("entries")?.firstOrNull { it.str("variableField") == field } ?: return null
        return e.rec("variableData")?.let { d -> d.rec("value")?.rec("alias")?.target()?.let { value(it, mode) as? Float } }
    }

    // ------------------------------------------------------------------ instances

    /** What instances change inside themselves: ways down through them and what is different at the end. */
    private class Changes(val at: Map<String, List<Pair<List<String>, Fields>>>) {
        companion object { val None = Changes(emptyMap()) }
    }

    /** A layer as it stands in the picture: its own fields under everything that instances around it change. */
    private class Layer(val f: Fields, val kids: List<Layer>, /** Its own record's number; inside an instance it isn't alone under it. */ val guid: String?, val inside: Boolean, val main: String? = null, val values: Map<String, String> = emptyMap())

    private fun changes(list: List<Fields>, own: String?): Changes {
        if (list.isEmpty()) return Changes.None
        val out = HashMap<String, MutableList<Pair<List<String>, Fields>>>()
        for (r in list) {
            var way = r.rec("guidPath")?.list("guids")?.map { "${it.int("sessionID")}:${it.int("localID")}" } ?: continue
            // (the way may begin with the component itself)
            if (own != null && way.size > 1 && way.first() == own) way = way.drop(1)
            if (way.isNotEmpty()) out.getOrPut(way.first()) { ArrayList() } += way.drop(1) to r
        }
        return Changes(out)
    }

    private val defRoot = HashMap<String, String>()
    /** A property of a variant stands for the one of its set. */
    private fun propId(id: String): String = defRoot.getOrPut(id) {
        var at = id
        for (i in 0 until 6) at = parents[at] ?: break
        at
    }
    private val parents: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        for (r in file.records) for (d in r.list("componentPropDefs")) { val a = d.id("id") ?: continue; d.id("parentPropDefId")?.let { m[a] = it } }
        m
    }

    /** What the properties of the component set in its instance: property → value. */
    private fun assigned(f: Fields, over: List<Fields>): Map<String, Any?> {
        val out = HashMap<String, Any?>()
        fun take(r: Fields) {
            for (a in r.list("componentPropAssignments")) {
                val id = propId(a.id("defID") ?: continue)
                val v = a.rec("value")
                val w = a.rec("varValue")?.rec("value")
                out[id] = v?.flag("boolValue") ?: v?.rec("textValue") ?: v?.id("guidValue") ?: w?.flag("boolValue") ?: w?.rec("textDataValue")
                    ?: w?.str("textValue")?.let { Made(mapOf("characters" to it)) } ?: w?.rec("symbolIdValue")?.let { s -> s.id() ?: s.rec("assetRef")?.str("key")?.let { k -> byKey[k]?.id() } } ?: continue
            }
        }
        take(f)
        over.asReversed().forEach(::take)
        return out
    }

    /** The fields that the component's properties decide in one of its layers. */
    private fun byProps(r: Fields, props: Map<String, Any?>): Fields? {
        if (props.isEmpty()) return null
        val out = HashMap<String, Any?>()
        fun set(field: String?, def: String?) {
            val v = props[propId(def ?: return)] ?: return
            when (field) {
                "VISIBLE" -> if (v is Boolean) out["visible"] = v
                "TEXT_DATA" -> if (v is Fields) out["textData"] = v
                "OVERRIDDEN_SYMBOL_ID" -> if (v is String) byGuid[v]?.rec("guid")?.let { out["overriddenSymbolID"] = it }
            }
        }
        for (p in r.list("componentPropRefs")) if (p.flag("isDeleted") != true) set(p.str("componentPropNodeField"), p.id("defID"))
        for (e in r.rec("parameterConsumptionMap")?.list("entries").orEmpty()) set(e.str("variableField"), e.rec("variableData")?.rec("value")?.rec("propRefValue")?.id("defId"))
        return if (out.isEmpty()) null else Made(out)
    }

    /** Fields that belong to the component itself, not to what is made from it. */
    private val ofMain = setOf("guid", "parentIndex", "type", "componentPropDefs", "isStateGroup", "key", "isPublishable", "isSymbolPublishable", "transform", "symbolDescription", "description", "horizontalConstraint", "verticalConstraint",
        "stackChildPrimaryGrow", "stackChildAlignSelf", "stackPositioning", "componentPropRefs", "parameterConsumptionMap", "prototypeStartingPoint", "variantPropSpecs", "overrideKey")

    private class FromMain(private val main: Fields, private val own: Fields, private val not: Set<String>) : Fields() {
        override fun get(name: String): Any? = own[name] ?: if (name in not) null else main[name]
    }

    /** What is said of an instance inside it may be out of date about its size: that is the instance's own. */
    /** The numbers of a layer inside an instance made bigger or smaller as a whole (its places and sizes are written down already). */
    private class Scaled(val r: Fields, val k: Float) : Fields() {
        override fun get(name: String): Any? = when (name) {
            in NUMBERS -> (r[name] as? Float)?.times(k)
            "variableConsumptionMap" -> null
            "lineHeight", "letterSpacing" -> r.rec(name)?.let { v -> if (v.str("units") == "PIXELS") Made(mapOf("units" to "PIXELS", "value" to (v.num("value") ?: 0f) * k)) else v }
            "effects" -> (r[name] as? List<*>)?.map { e -> (e as? Fields)?.let { f -> Over(f, listOf(Made(listOf("radius", "spread", "startRadius").associateWith { n -> f.num(n)?.times(k) } + ("offset" to f.rec("offset")?.let { o -> Made(mapOf("x" to (o.num("x") ?: 0f) * k, "y" to (o.num("y") ?: 0f) * k)) }) + ("radiusVar" to null)))) } }
            "textData" -> r.rec(name)?.let { d -> Over(d, listOf(Made(mapOf("styleOverrideTable" to d.list("styleOverrideTable").map { Scaled(it, k) })))) }
            "dashPattern" -> r.values(name).map { (it as? Float)?.times(k) ?: it }
            else -> r[name]
        }
        companion object {
            val NUMBERS = setOf("fontSize", "strokeWeight", "borderTopWeight", "borderRightWeight", "borderBottomWeight", "borderLeftWeight", "cornerRadius", "rectangleTopLeftCornerRadius", "rectangleTopRightCornerRadius",
                "rectangleBottomRightCornerRadius", "rectangleBottomLeftCornerRadius", "stackSpacing", "stackCounterSpacing", "stackPadding", "stackHorizontalPadding", "stackVerticalPadding", "stackPaddingRight", "stackPaddingBottom", "paragraphSpacing")
        }
    }

    private class NotPlace(val r: Fields) : Fields() { override fun get(name: String): Any? = if (name == "size" || name == "transform" || name == "guidPath") null else r[name] }

    private fun said(values: Map<String, Any?>): Map<String, String> =
        values.entries.mapNotNull { (k, v) -> (when (v) { is Boolean -> "$v"; is Fields -> v.str("characters"); is String -> "guid:$v"; else -> null })?.let { k to it } }.toMap()

    private var expanded = 0

    /** [r] with everything inside it; [sets] — what the instances around it change, the outermost first. */
    private fun layer(r: Fields, sets: List<Changes>, props: Map<String, Any?>, inside: Boolean, trail: List<String>, zoom: Float = 1f): Layer {
        val guid = r.id()
        val keys = listOfNotNull(guid, r.id("overrideKey")).distinct()
        val here = ArrayList<Fields>(); val deeper = ArrayList<Changes>()
        for (s in sets) {
            var rest: HashMap<String, MutableList<Pair<List<String>, Fields>>>? = null
            for (k in keys) for ((way, f) in s.at[k].orEmpty()) if (way.isEmpty()) here += f else { val m = rest ?: HashMap<String, MutableList<Pair<List<String>, Fields>>>().also { rest = it }; m.getOrPut(way.first()) { ArrayList() } += way.drop(1) to f }
            rest?.let { deeper += Changes(it) }
        }
        byProps(r, props)?.let { here.add(0, it) }
        fun Fields.zoomed() = if (zoom == 1f) this else Scaled(this, zoom)
        val f: Fields = (if (here.isEmpty()) r else Over(r, here)).zoomed()
        if (r.str("type") == "INSTANCE" && file.whole) return Layer(f, kids[guid ?: ""].orEmpty().map { layer(it, sets, props, inside, trail, zoom) }, guid, inside, f.rec("symbolData")?.id("symbolID"), said(assigned(r, here)))
        if (r.str("type") != "INSTANCE") return Layer(f, kids[guid ?: ""].orEmpty().map { layer(it, sets, props, inside, trail, zoom) }, guid, inside, f.id("overriddenSymbolID") ?: f.rec("symbolData")?.id("symbolID"))
        // An instance: its component, seen through its own changes and those of whatever is around it
        val own = f.rec("symbolData")
        val mainId = f.id("overriddenSymbolID") ?: own?.id("symbolID")
        val main = mainId?.let { byGuid[it] }
        if (main == null || mainId in trail || trail.size > 24 || expanded > 400_000) return Layer(f, emptyList(), guid, inside)
        val mine = changes(f.list("derivedSymbolData") + own?.list("symbolOverrides").orEmpty(), mainId)
        // (what is said of the component itself is said of the instance)
        val self = mine.at[mainId].orEmpty().filter { it.first.isEmpty() }.map { it.second } + main.id("overrideKey")?.let { k -> mine.at[k].orEmpty().filter { it.first.isEmpty() }.map { it.second } }.orEmpty()
        val base = FromMain(main, if (self.isEmpty()) r else Over(r, self.map { NotPlace(it) }), ofMain)
        val full = (if (here.isEmpty()) base else Over(base, here)).zoomed()
        val inner = zoom * (own?.num("uniformScaleFactor")?.takeIf { it > 0f } ?: 1f)
        val values = assigned(r, here)
        val list = kids[mainId].orEmpty()
        expanded += list.size
        val next = trail + mainId
        return Layer(full, list.map { layer(it, deeper + mine, values, true, next, inner) }, guid, inside, mainId, said(values))
    }

    // ------------------------------------------------------------------ pages

    fun document(): Document {
        readCollections()
        val root = file.records.firstOrNull { it.str("type") == "DOCUMENT" }?.id()
        val canvases = (root?.let { kids[it] } ?: file.records.filter { it.str("type") == "CANVAS" }).filter { it.str("type") == "CANVAS" && it.flag("internalOnly") != true && it.flag("isPageDivider") != true }
        val pages = canvases.map { page(it) }.ifEmpty { listOf(Page(newId(), "Page 1", stray())) }
        // Interactions name layers that may be further on: they are tied up when everything is there
        val linked = pages.map { p -> p.copy(nodes = p.nodes.map { finish(it) }, flows = flows[p.id].orEmpty()) }
        val (modes, vars) = variables()
        return Document(id = newId(), name = file.name.ifBlank { "Figma" }, pages = linked, images = pictures(), styles = styles(), varModes = modes, colorVars = vars)
    }

    /** The layers of a piece from the clipboard, as they stood, and the pictures in them. */
    fun layers(): Pair<List<Node>, Map<String, String>> {
        readCollections()
        val out = ArrayList<Node>()
        for (c in file.records.filter { it.str("type") == "CANVAS" && it.flag("internalOnly") != true }) out += page(c).nodes
        if (out.isEmpty()) out += stray()
        return out.map { finish(it) } to pictures()
    }

    /** Layers whose parent didn't come along. */
    private fun stray(): List<Node> {
        val out = ArrayList<Node>()
        for (r in file.records) {
            val p = r.rec("parentIndex")?.id()
            if (r.str("type") in OUTSIDE || r.str("phase") == "REMOVED" || p != null && byGuid[p]?.str("type") !in OUTSIDE) continue
            if (p != null && byGuid[p]?.flag("internalOnly") == true) continue
            emit(layer(r, emptyList(), emptyMap(), false, emptyList()), Mat.One, null, null, out)
        }
        settle(out, 0)
        return out
    }

    /**
     * Everything stands where Figma put it. Where this app's auto layout would put it elsewhere (Figma has more kinds of it), the frame
     * lets go of what makes the difference: of hugging or filling on that side, and in the end of its auto layout.
     */
    private fun settle(out: MutableList<Node>, from: Int) {
        val inside = HashMap<String, MutableList<Int>>(); val index = HashMap<String, Int>()
        for (i in from until out.size) { index[out[i].id] = i; out[i].parentId?.let { inside.getOrPut(it) { ArrayList() } += i } }
        for (i in from until out.size) {
            val f0 = out[i]
            var lay = f0.layout ?: continue
            val pl = f0.parentId?.let { index[it] }?.let { out[it].layout }?.takeIf { !f0.absolute }
            // Filled by the frame around it on a side, it doesn't hug on it
            if (f0.fillW && pl != null && !pl.hugsW && lay.hugsW || f0.fillH && pl != null && !pl.hugsH && lay.hugsH)
                lay = lay.copy(hugW = lay.hugsW && !(f0.fillW && pl?.hugsW == false), hugH = lay.hugsH && !(f0.fillH && pl?.hugsH == false), hug = false)
            val kids = inside[f0.id].orEmpty().filter { out[it].visible && !out[it].absolute }
            if (kids.isEmpty()) { out[i] = f0.copy(layout = lay.copy(hug = false, hugW = false, hugH = false)); continue }
            val box = f0.copy(parentId = null, fillW = false, fillH = false, rotation = 0f)
            val c = f0.center()
            val a = -f0.rotation * PI.toFloat() / 180f
            val stand = kids.map { k ->
                val n = out[k]
                val up = if (f0.rotation == 0f) n else { val q = n.center(); val dx = q.x - c.x; val dy = q.y - c.y; n.copy(x = c.x + dx * cos(a) - dy * sin(a) - n.w / 2f, y = c.y + dx * sin(a) + dy * cos(a) - n.h / 2f, rotation = n.rotation - f0.rotation) }
                up.copy(layout = null)
            }
            val fills = kids.map { out[it].fillW to out[it].fillH }.toMutableList()
            fun off(l: AutoLayout, k: Int = -1): Float { // by how much the farthest child, or [k]'s size, is off
                val r = (listOf(box.copy(layout = l)) + stand.mapIndexed { j, n -> n.copy(fillW = fills[j].first, fillH = fills[j].second) }).applyAutoLayout()
                if (abs(r[0].w - box.w) > 1f || abs(r[0].h - box.h) > 1f) return Float.MAX_VALUE
                var worst = 0f
                for (j in stand.indices) { val b = r[j + 1]; val o = stand[j]; worst = max(worst, max(max(abs(b.x - o.x), abs(b.y - o.y)), max(abs(b.w - o.w), abs(b.h - o.h)))) }
                return worst
            }
            fun tryAll(): Boolean {
                if (off(lay) <= 1.2f) return true
                // Sides that wouldn't come out as they are
                val r = (listOf(box.copy(layout = lay)) + stand.mapIndexed { j, n -> n.copy(fillW = fills[j].first, fillH = fills[j].second) }).applyAutoLayout()
                val w = abs(r[0].w - box.w) > 1f; val h = abs(r[0].h - box.h) > 1f
                if (w || h) { lay = lay.copy(hug = false, hugW = lay.hugsW && !w, hugH = lay.hugsH && !h); if (off(lay) <= 1.2f) return true }
                val r2 = (listOf(box.copy(layout = lay)) + stand.mapIndexed { j, n -> n.copy(fillW = fills[j].first, fillH = fills[j].second) }).applyAutoLayout()
                var other = false
                for (j in stand.indices) {
                    val fw = abs(r2[j + 1].w - stand[j].w) > 1f; val fh = abs(r2[j + 1].h - stand[j].h) > 1f
                    if (fw || fh) { fills[j] = (fills[j].first && !fw) to (fills[j].second && !fh); other = true }
                }
                if (other && off(lay) <= 1.2f) return true
                // Letters on one line of a row, or a gap that isn't what is written
                val near = LayoutAlign.entries.map { lay.copy(align = it) to off(lay.copy(align = it)) }.minBy { it.second }
                if (near.second <= 2.1f) { lay = near.first; return true }
                return false
            }
            if (tryAll()) out[i] = f0.copy(layout = lay)
            else { out[i] = f0.copy(layout = null); for (j in fills.indices) fills[j] = false to false }
            for ((j, k) in kids.withIndex()) if (out[k].fillW != fills[j].first || out[k].fillH != fills[j].second) out[k] = out[k].copy(fillW = fills[j].first, fillH = fills[j].second)
        }
    }

    private val flows = HashMap<String, List<Flow>>()

    private fun page(c: Fields): Page {
        val out = ArrayList<Node>()
        val id = newId()
        val mode = main?.modes?.firstOrNull()?.first
        for (r in kids[c.id() ?: ""].orEmpty()) if (r.str("type") !in OUTSIDE) emit(layer(r, emptyList(), emptyMap(), false, emptyList()), Mat.One, null, mode, out)
        settle(out, 0)
        flows[id] = kids[c.id() ?: ""].orEmpty().mapNotNull { r ->
            val s = r.rec("prototypeStartingPoint") ?: return@mapNotNull null
            made[r.id()]?.let { Flow(newId(), s.str("name")?.ifBlank { null } ?: "Flow", it, s.str("description").orEmpty()) }
        }
        val bg = c.rec("backgroundColor")?.takeIf { c.flag("backgroundEnabled") != false }?.let { color(it, c.num("backgroundOpacity") ?: 1f) } ?: 0L
        // (Figma's usual grey is this app's usual background)
        return Page(id, c.str("name")?.trim()?.ifBlank { null } ?: "Page", out, background = if (bg == 0xFFF5F5F5L || bg == 0xFFE5E5E5L || bg ushr 24 == 0L) 0L else bg,
            protoBg = c.rec("prototypeBackgroundColor")?.let { color(it) } ?: 0L)
    }

    // ------------------------------------------------------------------ a layer

    private fun emit(l: Layer, around: Mat, parent: String?, mode0: String?, out: MutableList<Node>) {
        val f = l.f
        val type = f.str("type") ?: return
        if (type in OUTSIDE || f.flag("isSoftDeleted") == true) return
        val w = (f.rec("size")?.num("x") ?: 0f).takeIf { it.isFinite() } ?: 0f
        val h = (f.rec("size")?.num("y") ?: 0f).takeIf { it.isFinite() } ?: 0f
        val m = around * Mat.of(f.rec("transform"))
        // Turned and, when the plane is mirrored, flipped the way that needs the smaller turn
        var flipX = false; var flipY = false
        var turn = atan2(m.b, m.a)
        if (m.det < 0) { val t = atan2(-m.b, -m.a); if (abs(t) < abs(turn)) { turn = t; flipX = true } else flipY = true }
        val deg = (turn * 180.0 / PI).toFloat().let { if (abs(it) < 0.005f) 0f else it }
        val cx = m.x(w / 2.0, h / 2.0); val cy = m.y(w / 2.0, h / 2.0)
        val id = newId()
        if (l.guid != null && !l.inside) made[l.guid] = id

        val mode = if (main != null) f.rec("variableModeBySetMap")?.list("entries")?.firstOrNull { e -> e.rec("variableSetID")?.let { it.id() ?: it.rec("assetRef")?.str("key")?.let { k -> byKey[k]?.id() } } == main?.id }?.id("variableModeID") ?: mode0 else mode0
        val say = Say(f, w, h, mode)

        val box = type == "FRAME" || type == "SYMBOL" || type == "INSTANCE" || type == "SECTION" || type == "SLIDE" || type == "RESPONSIVE_SET" || type == "WEBPAGE"
        val stack = f.str("stackMode")?.takeIf { it != "NONE" }
        val group = type == "GROUP" || type == "FRAME" && f.flag("resizeToFit") == true && stack == null
        val base = Node(
            id = id, type = NodeType.RECT, name = f.str("name")?.ifBlank { null } ?: type.lowercase(), parentId = parent,
            x = (cx - w / 2.0).toFloat(), y = (cy - h / 2.0).toFloat(), w = w, h = h, rotation = deg,
            opacity = (f.tied("OPACITY", mode)?.let { it / 100f } ?: f.num("opacity") ?: 1f).coerceIn(0f, 1f), visible = f.flag("visible") != false, locked = f.flag("locked") == true,
            fills = say.fills, strokes = say.strokes, effects = say.effects, blend = blend(f.str("blendMode")),
            cornerRadius = say.corner, cornerRadii = say.corners.let { c -> if (flipX && c.size == 4) listOf(c[1], c[0], c[3], c[2]) else if (flipY && c.size == 4) listOf(c[3], c[2], c[1], c[0]) else c },
            cornerSmoothing = (f.num("cornerSmoothing") ?: 0f).coerceIn(0f, 1f),
            constraintH = side(f.str("horizontalConstraint")), constraintV = side(f.str("verticalConstraint")),
            isMask = f.flag("mask") == true, lockAspect = f.flag("proportionsConstrained") == true || f.rec("targetAspectRatio")?.rec("value") != null,
            absolute = f.str("stackPositioning") == "ABSOLUTE", limits = limits(f),
            scrollFixed = f.str("scrollBehavior") == "FIXED_WHEN_CHILD_OF_SCROLLING_FRAME", scrollSticky = f.str("scrollBehavior") == "STICKY_SCROLLS",
            propVisible = say.prop("VISIBLE"), propText = say.prop("TEXT_DATA"), propSwap = say.prop("OVERRIDDEN_SYMBOL_ID"),
        )
        val node: Node? = when {
            group -> base.copy(type = NodeType.GROUP, rotation = 0f, fills = emptyList(), strokes = emptyList(), cornerRadius = 0f, cornerRadii = emptyList())
            box -> base.copy(
                type = NodeType.FRAME, clip = if (type == "SECTION") false else f.flag("frameMaskDisabled") != true,
                layout = stack?.let { say.layout(it) }, varMode = if (mode != mode0) mode?.let { "fv$it" } else null,
                overflow = when (f.str("scrollDirection")) { "VERTICAL" -> 1; "HORIZONTAL" -> 2; "BOTH" -> 3; else -> 0 },
                isComponent = type == "SYMBOL" && !l.inside, isComponentSet = f.flag("isStateGroup") == true && !l.inside,
                componentProps = if (type == "SYMBOL" && !l.inside || f.flag("isStateGroup") == true) props(f) else emptyList(),
                mainId = l.main?.takeIf { type == "INSTANCE" }?.let { "fig:$it" }, propValues = l.values,
                overlay = overlay(f),
            )
            type == "TEXT" || type == "TEXT_PATH" -> text(base, f, say, flipX, flipY)
            type == "RECTANGLE" || type == "ROUNDED_RECTANGLE" || type == "MEDIA" -> photo(base, f, flipX, flipY) ?: base
            type == "ELLIPSE" -> base.copy(type = NodeType.ELLIPSE, cornerRadius = 0f, cornerRadii = emptyList()).let { n ->
                val a = f.rec("arcData") ?: return@let photo(n, f, flipX, flipY)?.takeIf { false } ?: n
                val s = ((a.num("startingAngle") ?: 0f) * 180f / PI.toFloat()); val e = ((a.num("endingAngle") ?: (2f * PI.toFloat())) * 180f / PI.toFloat())
                var sweep = e - s; var start = s
                if (sweep < 0f) { start += sweep; sweep = -sweep }
                if (flipX) start = 180f - start - sweep; if (flipY) start = -start - sweep
                n.copy(arcStart = ((start % 360f) + 360f) % 360f, arcSweep = sweep.coerceIn(0f, 360f), arcRatio = (a.num("innerRadius") ?: 0f).coerceIn(0f, 0.99f))
            }
            type == "REGULAR_POLYGON" -> base.copy(type = NodeType.POLYGON, sides = (f.int("count") ?: 3).coerceIn(3, 100), rotation = if (flipY) deg + 180f else deg)
            type == "STAR" -> base.copy(type = NodeType.STAR, sides = (f.int("count") ?: 5).coerceIn(3, 100), innerRatio = (f.num("starInnerScale") ?: 0.382f).coerceIn(0.01f, 1f), rotation = if (flipY) deg + 180f else deg)
            type == "LINE" -> line(base, f, m, w)
            type == "VECTOR" && patches(base, f, say, w, h, flipX, flipY, mode, out) -> return
            type == "VECTOR" || type == "BOOLEAN_OPERATION" || type == "SHAPE_WITH_TEXT" || type == "HIGHLIGHT" || type == "WASHI_TAPE" -> vector(base, f, w, h, flipX, flipY)
            type == "STICKY" || type == "TABLE" || type == "TABLE_CELL" || type == "CODE_BLOCK" || type == "WIDGET" || type == "STAMP" -> base.copy(type = NodeType.FRAME)
            l.kids.isNotEmpty() -> base.copy(type = NodeType.FRAME, clip = false)
            else -> null
        }
            ?.let { n -> n.copy(effects = n.effects.map { e -> shadow(e, n, l) }) }
        if (node == null) return
        val withFill = fillIn(node, f, parentStack = stackAround)
        val proto = interactions(f)
        val done = if (proto.isEmpty()) withFill else withFill.copy(interactions = proto)
        // A text in a box of its own height, set to the middle or the bottom of it: a box is made for it
        if (done.type == NodeType.TEXT && boxed != null) { out += boxed!!.copy(interactions = done.interactions); out += done.copy(interactions = emptyList()); boxed = null; return }
        val at = out.size
        out += done
        if (type == "BOOLEAN_OPERATION" || done.type == NodeType.TEXT || done.type == NodeType.IMAGE) return
        val was = stackAround
        stackAround = if (done.layout != null) stack else null
        for (k in l.kids) emit(k, m, id, mode, out)
        stackAround = was
        if (f.flag("stackReverseZIndex") == true && done.layout != null && (f.num("stackSpacing") ?: 0f) < 0f) out[at] = done.copy(layout = null)
        if (done.type == NodeType.FRAME || done.type == NodeType.RECT) sides(done, f, out, at)
        // An empty group is nothing
        if (done.type == NodeType.GROUP && out.size == at + 1) out.removeAt(at)
    }

    /** Figma's shadow falls from what is seen: from the content when the layer itself paints nothing; and it isn't seen through the layer. */
    private fun shadow(e: Effect, n: Node, l: Layer): Effect {
        if (e.type != EffectType.DROP_SHADOW || n.type == NodeType.TEXT || n.type == NodeType.IMAGE) return e
        val paints = n.fills.filter { it.visible }
        val open = n.type == NodeType.LINE || n.type == NodeType.PATH && !n.closed
        if (n.type == NodeType.GROUP || open || paints.isEmpty() && (l.kids.isNotEmpty() || n.strokes.any { it.visible })) return e.copy(shape = true)
        val solid = paints.any { it.type == FillType.SOLID && (it.color ushr 24) == 0xFFL || it.type == FillType.IMAGE && it.opacity > 0.99f || it.type != FillType.SOLID && it.opacity > 0.99f && it.stops.all { s -> (s.color ushr 24) == 0xFFL } }
        return if (solid) e else e.copy(cut = true)
    }

    private fun limits(f: Fields): SizeLimits? {
        val a = f.rec("minSize")?.rec("value"); val b = f.rec("maxSize")?.rec("value")
        if (a == null && b == null) return null
        fun Fields?.side(n: String) = this?.num(n)?.takeIf { it.isFinite() && it > 0f }
        return SizeLimits(a.side("x"), b.side("x"), a.side("y"), b.side("y")).takeIf { !it.isNone }
    }

    /** The way the frame around the layer being read stacks its layers. */
    private var stackAround: String? = null
    private var boxed: Node? = null

    /** Figma's "Fill container", as the sides it means here. */
    private fun fillIn(n: Node, f: Fields, parentStack: String?): Node {
        if (parentStack == null || n.absolute) return n
        val along = (f.num("stackChildPrimaryGrow") ?: 0f) > 0f
        val across = f.str("stackChildAlignSelf") == "STRETCH"
        if (!along && !across) return n
        val row = parentStack == "HORIZONTAL"
        return n.copy(fillW = if (row) along else across, fillH = if (row) across else along)
    }

    /** A frame with a line only on some of its sides: this app draws a stroke all around, so the lines become thin layers. */
    private fun sides(n: Node, f: Fields, out: MutableList<Node>, at: Int) {
        if (n.strokes.isEmpty() || f.flag("borderStrokeWeightsIndependent") != true) return
        val all = f.num("strokeWeight") ?: 1f
        val t = f.num("borderTopWeight") ?: all; val r = f.num("borderRightWeight") ?: all; val b = f.num("borderBottomWeight") ?: all; val l = f.num("borderLeftWeight") ?: all
        if (t == r && r == b && b == l) { out[at] = out[at].copy(strokes = n.strokes.map { it.copy(width = t) }); return }
        val s = n.strokes.first()
        val paint = s.paint ?: Fill(s.color, varId = s.varId)
        if (out[at].type == NodeType.RECT) out[at] = out[at].copy(type = NodeType.FRAME)
        out[at] = out[at].copy(strokes = emptyList())
        if (n.rotation != 0f) return
        fun bar(name: String, x: Float, y: Float, w: Float, h: Float, ch: Int, cv: Int) { if (w > 0f && h > 0f) out += Node(newId(), NodeType.RECT, name, n.id, x, y, w, h, fills = listOf(paint), absolute = true, constraintH = ch, constraintV = cv) }
        bar("Border top", n.x, n.y, n.w, t, 2, 0); bar("Border right", n.x + n.w - r, n.y, r, n.h, 1, 2)
        bar("Border bottom", n.x, n.y + n.h - b, n.w, b, 2, 1); bar("Border left", n.x, n.y, l, n.h, 0, 2)
    }

    /** What a layer says of its looks. */
    private inner class Say(val f: Fields, val w: Float, val h: Float, val mode: String?) {
        private val fillStyle = f.style("styleIdForFill", "inheritFillStyleID")
        private val strokeStyle = f.style("styleIdForStrokeFill", "inheritFillStyleIDForStroke")
        private val effectStyle = f.style("styleIdForEffect", "inheritEffectStyleID")
        val fillPaints: List<Fields> = fillStyle?.list("fillPaints")?.ifEmpty { null } ?: f.list("fillPaints").ifEmpty { f.list("backgroundPaints") }
        val fills: List<Fill> = fillPaints.mapNotNull { paint(it, w, h, mode) }

        val strokes: List<StrokeStyle> = run {
            val paints = strokeStyle?.list("fillPaints")?.ifEmpty { null } ?: f.list("strokePaints")
            val width = f.tied("STROKE_WEIGHT", mode) ?: f.tied("BORDER_TOP_WEIGHT", mode)?.takeIf { f.flag("borderStrokeWeightsIndependent") != true } ?: f.num("strokeWeight") ?: 1f
            if (width <= 0f) return@run emptyList()
            val dash = f.values("dashPattern").mapNotNull { (it as? Number)?.toFloat() }
            paints.mapNotNull { paint(it, w, h, mode) }.map { p ->
                StrokeStyle(
                    color = if (p.type == FillType.SOLID) p.color else p.stops.firstOrNull()?.color ?: p.color, width = width, visible = p.visible, varId = p.varId, paint = if (p.type == FillType.SOLID) null else p,
                    align = when (f.str("strokeAlign")) { "INSIDE" -> 1; "OUTSIDE" -> 2; else -> 0 },
                    dash = dash.getOrElse(0) { 0f }, gap = dash.getOrElse(1) { dash.getOrElse(0) { 0f } },
                    join = when (f.str("strokeJoin")) { "ROUND" -> 1; "BEVEL" -> 2; else -> 0 }, cap = when (f.str("strokeCap")) { "ROUND" -> 1; "SQUARE" -> 2; else -> 0 },
                )
            }
        }

        val effects: List<Effect> = (effectStyle?.list("effects")?.ifEmpty { null } ?: f.list("effects")).mapNotNull { effect(it, h, mode) }

        val corners: List<Float> = run {
            val c = f.num("cornerRadius") ?: 0f
            val own = f.flag("rectangleCornerRadiiIndependent") == true
            val names = listOf("TOP_LEFT", "TOP_RIGHT", "BOTTOM_RIGHT", "BOTTOM_LEFT"); val fields = listOf("TopLeft", "TopRight", "BottomRight", "BottomLeft")
            val v = names.indices.map { i -> f.tied("RECTANGLE_${names[i]}_CORNER_RADIUS", mode) ?: f.num("rectangle${fields[i]}CornerRadius") ?: if (own) 0f else c }
            if (v.all { it == v[0] }) emptyList() else v
        }
        val corner: Float = run {
            if (corners.isNotEmpty()) return@run 0f
            f.tied("RECTANGLE_TOP_LEFT_CORNER_RADIUS", mode) ?: f.num("rectangleTopLeftCornerRadius") ?: f.tied("CORNER_RADIUS", mode) ?: f.num("cornerRadius") ?: 0f
        }.coerceAtLeast(0f)

        fun prop(field: String): String? =
            (f.list("componentPropRefs").firstOrNull { it.str("componentPropNodeField") == field && it.flag("isDeleted") != true }?.id("defID")
                ?: f.rec("parameterConsumptionMap")?.list("entries")?.firstOrNull { it.str("variableField") == field }?.rec("variableData")?.rec("value")?.rec("propRefValue")?.id("defId"))?.let { propId(it) }

        fun layout(stack: String): AutoLayout? {
            if (stack == "GRID") return null
            val row = stack == "HORIZONTAL"
            val all = f.num("stackPadding") ?: 0f
            fun pad(field: String, own: String) = (f.tied(field, mode) ?: f.num(own) ?: all).coerceAtLeast(0f)
            // Strokes that take room do it as padding
            val line = if (f.flag("bordersTakeSpace") == true && f.str("strokeAlign") != "OUTSIDE" && strokes.any { it.visible }) (if (f.str("strokeAlign") == "CENTER") 0.5f else 1f) else 0f
            fun edge(side: String) = if (line == 0f) 0f else line * ((if (f.flag("borderStrokeWeightsIndependent") == true) f.num("border${side}Weight") else null) ?: strokes.first().width)
            val l = pad("STACK_PADDING_LEFT", "stackHorizontalPadding") + edge("Left"); val t = pad("STACK_PADDING_TOP", "stackVerticalPadding") + edge("Top")
            val r = pad("STACK_PADDING_RIGHT", "stackPaddingRight") + edge("Right"); val b = pad("STACK_PADDING_BOTTOM", "stackPaddingBottom") + edge("Bottom")
            val along = f.str("stackPrimarySizing").let { it == null || it != "FIXED" }; val across = f.str("stackCounterSizing").let { it != null && it != "FIXED" }
            val spread = f.str("stackPrimaryAlignItems").let { it == "SPACE_BETWEEN" || it == "SPACE_EVENLY" }
            val wrap = f.str("stackWrap") == "WRAP" && row
            return AutoLayout(
                direction = if (row) LayoutDirection.HORIZONTAL else LayoutDirection.VERTICAL,
                gap = f.tied("STACK_SPACING", mode) ?: f.num("stackSpacing") ?: 0f, paddingH = l, paddingV = t, paddingR = r.takeIf { it != l || b != t }, paddingB = b.takeIf { it != t || r != l },
                align = when (f.str("stackCounterAlignItems")) { "CENTER" -> LayoutAlign.CENTER; "MAX", "BASELINE" -> LayoutAlign.END; else -> LayoutAlign.START },
                justify = when (f.str("stackPrimaryAlignItems")) { "CENTER" -> LayoutAlign.CENTER; "MAX" -> LayoutAlign.END; else -> LayoutAlign.START },
                hug = along && across, hugW = if (row) along else across, hugH = if (row) across else along, spaceBetween = spread,
                wrap = wrap, crossGap = if (wrap) f.tied("STACK_COUNTER_SPACING", mode) ?: f.num("stackCounterSpacing") else null,
            )
        }
    }

    private fun side(c: String?) = when (c) { "MAX", "FIXED_MAX" -> 1; "STRETCH" -> 2; "CENTER" -> 3; "SCALE" -> 4; else -> 0 }

    private fun blend(b: String?): LayerBlend = when (b) {
        null, "NORMAL", "PASS_THROUGH", "UNSET" -> LayerBlend.NORMAL
        "LINEAR_BURN" -> LayerBlend.COLOR_BURN
        "LINEAR_DODGE" -> LayerBlend.COLOR_DODGE
        else -> LayerBlend.entries.firstOrNull { it.name == b } ?: LayerBlend.NORMAL
    }

    // ------------------------------------------------------------------ paints and effects

    private fun paint(p: Fields, w: Float, h: Float, mode: String?): Fill? {
        val on = p.flag("visible") != false
        val o = (p.num("opacity") ?: 1f).coerceIn(0f, 1f)
        when (val type = p.str("type") ?: "SOLID") {
            "SOLID" -> {
                val v = p.rec("colorVar")?.rec("value")?.rec("alias")?.target()
                val c = v?.let { value(it, mode) as? Fields }
                val tied = v?.id()?.takeIf { v.str("variableResolvedType") == "COLOR" && o > 0.999f }
                return Fill(color = color(c ?: p.rec("color"), o), visible = on, varId = tied?.let { usedVars += it; "fv$it" })
            }
            "GRADIENT_LINEAR", "GRADIENT_RADIAL", "GRADIENT_ANGULAR", "GRADIENT_DIAMOND" -> {
                val vars = p.list("stopsVar")
                val stops = p.list("stops").mapIndexed { i, s ->
                    val v = vars.getOrNull(i)?.rec("colorVar")?.rec("value")?.rec("alias")?.target()?.let { value(it, mode) as? Fields }
                    GradientStop((s.num("position") ?: 0f).coerceIn(0f, 1f), color(v ?: s.rec("color")))
                }
                if (stops.isEmpty()) return null
                // The matrix leads from the layer to the gradient's own square; the handles are where that square lies in the layer
                val back = Mat.of(p.rec("transform")).inverse() ?: Mat.One
                fun at(x: Double, y: Double) = Pt(back.x(x, y).toFloat(), back.y(x, y).toFloat())
                val linear = type == "GRADIENT_LINEAR"
                var a = if (linear) at(0.0, 0.5) else at(0.5, 0.5); var b = at(1.0, 0.5)
                var across = 1f
                if (linear) {
                    // Here colours run straight across the line between the handles; there they may lie aslant: the line that gives the same picture
                    val m = p.rec("transform"); val gx = (m?.num("m00") ?: 1f) / w.coerceAtLeast(0.01f); val gy = (m?.num("m01") ?: 0f) / h.coerceAtLeast(0.01f)
                    val len = gx * gx + gy * gy
                    if (len > 1e-12f) b = Pt(a.x + gx / len / w.coerceAtLeast(0.01f), a.y + gy / len / h.coerceAtLeast(0.01f))
                } else {
                    val c = at(0.5, 1.0)
                    val along = hypot((b.x - a.x) * w, (b.y - a.y) * h); val wide = hypot((c.x - a.x) * w, (c.y - a.y) * h)
                    if (along > 0.01f && wide > 0.01f) across = wide / along
                }
                return Fill(
                    color = stops.first().color, visible = on, opacity = o, stops = stops.sortedBy { it.pos }, from = a, to = b, across = if (abs(across - 1f) < 0.01f) 1f else across,
                    type = when (type) { "GRADIENT_LINEAR" -> FillType.LINEAR; "GRADIENT_RADIAL" -> FillType.RADIAL; "GRADIENT_ANGULAR" -> FillType.ANGULAR; else -> FillType.STAR },
                    points = if (type == "GRADIENT_DIAMOND") 4 else 5, inner = if (type == "GRADIENT_DIAMOND") 0.71f else 0.5f,
                )
            }
            "IMAGE", "VIDEO" -> {
                val img = image(p) ?: return Fill(color = 0xFFD9D9D9L, visible = on, opacity = o, type = FillType.IMAGE)
                val back = if (p.str("imageScaleMode") == "STRETCH") Mat.of(p.rec("transform")).inverse() else null
                val whole = back == null || abs(back.a - 1) < 0.001 && abs(back.d - 1) < 0.001 && abs(back.e) < 0.001 && abs(back.f) < 0.001 && abs(back.b) < 0.001 && abs(back.c) < 0.001
                return Fill(
                    place = if (whole) emptyList() else back!!.run { listOf(a, c, e, b, d, f).map { it.toFloat() } },
                    color = 0xFFD9D9D9L, visible = on, type = FillType.IMAGE, imageId = img, opacity = o, adjust = adjust(p), turn = turns(p), tile = (p.num("scale") ?: 1f).coerceIn(0.01f, 20f),
                    imageMode = when (p.str("imageScaleMode")) { "FIT" -> 1; "STRETCH" -> 2; "TILE" -> 3; else -> 0 },
                )
            }
            "PATTERN", "NOISE", "CUSTOM", "EMOJI" -> return p.rec("color")?.let { Fill(color = color(it, o), visible = on) }
            else -> return null
        }
    }

    private fun turns(p: Fields) = (((p.num("rotation") ?: 0f) / 90f).roundToInt() % 4 + 4) % 4

    /** The picture of a paint, by its fingerprint; it is noted to go along. */
    private fun image(p: Fields): String? {
        val i = p.rec("image") ?: p.rec("animatedImage")
        i?.int("dataBlob")?.let { n -> file.blobs.getOrNull(n)?.takeIf { it.size > 8 }?.let { b -> val k = sha1(b).hex(); loose[k] = b; usedImages += k; return "fig-$k" } }
        val hash = when (val h = i?.get("hash")) { is ByteArray -> h.hex(); is String -> h; else -> null } ?: return null
        if (hash.isEmpty()) return null
        // (one that didn't come along keeps its name: it may be fetched later)
        if (hash !in file.images) { missing += hash; return "fig-$hash" }
        usedImages += hash
        return "fig-$hash"
    }

    private val loose = HashMap<String, ByteArray>()
    /** Pictures the file names but doesn't carry. */
    val missing = LinkedHashSet<String>()

    private fun pictures(): Map<String, String> = usedImages.mapNotNull { h -> (file.images[h] ?: loose[h])?.let { "fig-$h" to Base64.Default.encode(it) } }.toMap()

    private fun adjust(p: Fields): ImageAdjust? {
        val a = p.rec("paintFilter") ?: p.rec("filterColorAdjust") ?: return null
        fun v(n: String) = ((a.num(n) ?: 0f) * 100f).coerceIn(-100f, 100f)
        return ImageAdjust(exposure = v("exposure"), contrast = ((a.num("contrast") ?: 0f) * 333f).coerceIn(-100f, 100f), saturation = v("vibrance"), temperature = v("temperature"), tint = v("tint"), highlights = v("highlights"), shadows = v("shadows")).takeIf { !it.isZero }
    }

    /** A rectangle that is only a picture becomes a picture layer: with its crop, if it has one. */
    private fun photo(n: Node, f: Fields, flipX: Boolean, flipY: Boolean): Node? {
        val paints = n.fills.filter { it.visible }
        val p = Say(f, n.w, n.h, null).fillPaints.filter { it.flag("visible") != false }.singleOrNull()?.takeIf { it.str("type") == "IMAGE" || it.str("type") == "VIDEO" } ?: return null
        val fill = paints.singleOrNull() ?: return null
        if (fill.place.isNotEmpty() && (abs(fill.place[1]) > 0.001f || abs(fill.place[3]) > 0.001f || fill.place[0] <= 0f || fill.place[4] <= 0f)) return null // turned in its crop: stays a fill
        val a = fill.adjust
        var out = n.copy(
            type = NodeType.IMAGE, imageId = fill.imageId, fills = emptyList(), flipX = flipX, flipY = flipY, imageOpacity = fill.opacity, imageTurn = fill.turn, imageTile = fill.tile,
            exposure = a?.exposure ?: 0f, contrast = a?.contrast ?: 0f, saturation = a?.saturation ?: 0f, temperature = a?.temperature ?: 0f,
            adjust = a?.copy(exposure = 0f, contrast = 0f, saturation = 0f, temperature = 0f)?.takeIf { !it.isZero },
            imageScale = when (fill.imageMode) { 1 -> ImageScale.FIT; 2 -> ImageScale.STRETCH; 3 -> ImageScale.TILE; else -> ImageScale.FILL },
        )
        if (fill.place.isNotEmpty()) out = out.copy(imageScale = ImageScale.CROP, imgX = fill.place[2] * n.w, imgY = fill.place[5] * n.h, imgW = fill.place[0] * n.w, imgH = fill.place[4] * n.h)
        return out
    }

    private fun effect(e: Fields, h: Float, mode: String?): Effect? {
        fun v(name: String) = e.rec("${name}Var")?.rec("value")?.rec("alias")?.target()?.let { value(it, mode) }
        val on = e.flag("visible") != false
        val r = (v("radius") as? Float ?: e.num("radius") ?: 0f).coerceAtLeast(0f)
        val c = color(v("color") as? Fields ?: e.rec("color"))
        val o = e.rec("offset")
        return when (e.str("type")) {
            "DROP_SHADOW", "INNER_SHADOW" -> Effect(if (e.str("type") == "DROP_SHADOW") EffectType.DROP_SHADOW else EffectType.INNER_SHADOW, on, c, v("x") as? Float ?: o?.num("x") ?: 0f, v("y") as? Float ?: o?.num("y") ?: 0f, r, v("spread") as? Float ?: e.num("spread") ?: 0f)
            "FOREGROUND_BLUR" -> Effect(EffectType.LAYER_BLUR, on, blur = r)
            "BACKGROUND_BLUR" -> if (e.str("blurOpType") != "PROGRESSIVE") Effect(EffectType.BACKGROUND_BLUR, on, blur = r) else {
                val a = e.rec("startOffset"); val b = e.rec("endOffset")
                val ax = a?.num("x") ?: 0.5f; val ay = a?.num("y") ?: 0f; val bx = b?.num("x") ?: 0.5f; val by = b?.num("y") ?: 1f
                val r0 = e.num("startRadius") ?: 0f
                // From the clear end to the blurred one
                val (cx, cy) = if (r0 <= r) ax to ay else bx to by; val (fx, fy) = if (r0 <= r) bx to by else ax to ay
                val down = abs(fy - cy) >= abs(fx - cx)
                val dir = if (down) (if (fy > cy) 1 else 0) else if (fx > cx) 3 else 2
                fun part(x: Float, y: Float): Float { val p = if (down) y else x; return ((if (dir == 1 || dir == 3) 1f - p else p) * 100f).coerceIn(0f, 100f) }
                Effect(EffectType.BACKGROUND_BLUR, on, blur = max(r, r0), progressive = true, progStart = part(cx, cy), progEnd = part(fx, fy), progDir = dir)
            }
            "NOISE", "GRAIN" -> Effect(EffectType.NOISE, on, c, 0f, 0f, 0f, size = (e.rec("noiseSize")?.num("x") ?: e.num("radius") ?: 1f).coerceIn(0.5f, 8f), density = (e.num("density") ?: 0.5f).coerceIn(0f, 1f))
            "GLASS" -> Effect(
                EffectType.GLASS, on, blur = r, angle = (e.num("specularAngle") ?: -45f).let { a -> if (abs(a) <= 6.3f && a != 0f) a * 180f / PI.toFloat() else a }.let { ((it + 540f) % 360f) - 180f },
                light = ((e.num("specularIntensity") ?: 0.8f) * 100f).coerceIn(0f, 100f), refraction = ((e.num("refractionIntensity") ?: 0.8f) * 100f).coerceIn(0f, 100f),
                depth = (e.num("refractionRadius") ?: 20f).coerceIn(1f, 1000f), dispersion = ((e.num("chromaticAberration") ?: 0f) * 100f).coerceIn(0f, 100f), splay = ((e.num("bevelSize") ?: 0f) * 100f).coerceIn(0f, 100f),
            )
            else -> null
        }
    }

    // ------------------------------------------------------------------ outlines

    private class Bytes(val b: ByteArray) {
        var p = 0
        val more get() = p < b.size
        fun u8() = b[p++].toInt() and 0xFF
        fun i32(): Int { val v = (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8) or ((b[p + 2].toInt() and 0xFF) shl 16) or ((b[p + 3].toInt() and 0xFF) shl 24); p += 4; return v }
        fun f32() = Float.fromBits(i32())
    }

    private fun commands(blob: Int?): List<Seg> {
        val b = Bytes(file.blobs.getOrNull(blob ?: return emptyList()) ?: return emptyList())
        val out = ArrayList<Seg>()
        fun p(n: Int) = List(n) { b.f32() }
        runCatching {
            while (b.more) when (b.u8()) { 0 -> out += Seg(4); 1 -> out += Seg(0, p(2)); 2 -> out += Seg(1, p(2)); 3 -> out += Seg(2, p(4)); 4 -> out += Seg(3, p(6)); else -> return out }
        }
        return out
    }

    private class Net(val v: FloatArray, val style: IntArray, /** start, end, tangents */ val s: List<FloatArray>, val from: IntArray, val to: IntArray, val regions: List<Pair<Boolean, List<IntArray>>>)

    private fun network(blob: Int?): Net? = runCatching {
        val b = Bytes(file.blobs.getOrNull(blob ?: return null) ?: return null)
        val nv = b.i32(); val ns = b.i32(); val nr = b.i32()
        if (nv < 0 || ns < 0 || nr < 0 || nv > 2_000_000 || ns > 2_000_000) return null
        val v = FloatArray(nv * 2); val st = IntArray(nv)
        for (i in 0 until nv) { st[i] = b.i32(); v[i * 2] = b.f32(); v[i * 2 + 1] = b.f32() }
        val from = IntArray(ns); val to = IntArray(ns)
        val s = List(ns) { i -> b.i32(); from[i] = b.i32(); val a = b.f32(); val c = b.f32(); to[i] = b.i32(); floatArrayOf(a, c, b.f32(), b.f32()) }
        val r = List(nr) { val word = b.i32(); (word and 1 == 0) to List(b.i32()) { IntArray(b.i32()) { b.i32() } } }
        Net(v, st, s, from, to, r)
    }.getOrNull()

    /** The lines of a network, end to end where they meet; a line that comes back to its start is closed. */
    private fun Net.chains(kx: Float, ky: Float): List<Seg> {
        val out = ArrayList<Seg>()
        val used = BooleanArray(s.size)
        val at = HashMap<Int, MutableList<Int>>()
        for (i in s.indices) { at.getOrPut(from[i]) { ArrayList() } += i; at.getOrPut(to[i]) { ArrayList() } += i }
        fun draw(i: Int, back: Boolean) {
            val a = if (back) to[i] else from[i]; val z = if (back) from[i] else to[i]
            val t = s[i]; val ta = if (back) 2 else 0; val tz = if (back) 0 else 2
            if (t.all { it == 0f }) out += Seg(1, listOf(v[z * 2] * kx, v[z * 2 + 1] * ky))
            else out += Seg(3, listOf((v[a * 2] + t[ta]) * kx, (v[a * 2 + 1] + t[ta + 1]) * ky, (v[z * 2] + t[tz]) * kx, (v[z * 2 + 1] + t[tz + 1]) * ky, v[z * 2] * kx, v[z * 2 + 1] * ky))
        }
        fun walk(first: Int, start: Int) {
            out += Seg(0, listOf(v[start * 2] * kx, v[start * 2 + 1] * ky))
            var i = first; var p = start
            while (true) {
                used[i] = true
                val back = to[i] == p && from[i] != p
                draw(i, back)
                p = if (back) from[i] else to[i]
                if (p == start) { out += Seg(4); return }
                val next = at[p].orEmpty().filter { !used[it] }
                if (at[p].orEmpty().size != 2 || next.isEmpty()) return
                i = next.first()
            }
        }
        // From loose ends and crossings first, then what is left: rings
        for ((p, l) in at) if (l.size != 2) for (i in l) if (!used[i]) walk(i, p)
        for (i in s.indices) if (!used[i]) walk(i, from[i])
        return out
    }

    private fun List<Seg>.box(): FloatArray? {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (s in this) for (i in s.p.indices) if (i % 2 == 0) { l = min(l, s.p[i]); r = max(r, s.p[i]) } else { t = min(t, s.p[i]); b = max(b, s.p[i]) }
        return if (l <= r) floatArrayOf(l, t, r, b) else null
    }

    private fun vector(n: Node, f: Fields, w: Float, h: Float, flipX: Boolean, flipY: Boolean): Node? {
        val data = f.rec("vectorData")
        val size = data?.rec("normalizedSize")
        val kx = size?.num("x")?.takeIf { it > 0f && w > 0f }?.let { w / it } ?: 1f
        val ky = size?.num("y")?.takeIf { it > 0f && h > 0f }?.let { h / it } ?: 1f
        val net = network(data?.int("vectorNetworkBlob"))
        val fillPaths = f.list("fillGeometry")
        val filled = fillPaths.flatMap { commands(it.int("commandsBlob")) }
        val drawn = n.strokes.any { it.visible }
        // Closed all the way: the ready outline is good for both (its corners are rounded already). Loose ends: the lines themselves
        val open = net != null && net.s.isNotEmpty() && run { val c = IntArray(net.v.size / 2); for (i in net.s.indices) { c[net.from[i]]++; c[net.to[i]]++ }; c.any { it == 1 || it > 2 } }
        var evenOdd = fillPaths.firstOrNull()?.str("windingRule") == "ODD"
        val segs = when {
            filled.isNotEmpty() && !(drawn && open) -> filled
            net != null && net.s.isNotEmpty() -> { if (net.regions.isNotEmpty()) evenOdd = net.regions.first().first; net.chains(kx, ky) }
            filled.isNotEmpty() -> filled
            else -> {
                // Only its drawn stroke is known: that outline, filled with the stroke's colour
                val line = f.list("strokeGeometry").flatMap { commands(it.int("commandsBlob")) }
                if (line.isEmpty()) return null
                val s = n.strokes.firstOrNull { it.visible }
                return n.copy(type = NodeType.PATH, segs = line.mirrored(flipX, flipY, w, h), closed = true, fills = listOfNotNull(s?.paint ?: s?.let { Fill(it.color, varId = it.varId) }), strokes = emptyList(), cornerRadius = 0f, cornerRadii = emptyList()).squared()
            }
        }
        // Loose ends that carry an arrow
        val ends = data?.list("styleOverrideTable").orEmpty().associateBy { it.int("styleID") ?: 0 }
        val arrows = if (net != null && net.s.size == 1 && ends.isNotEmpty()) listOf(net.from[0], net.to[0]).map { ends[net.style[it]]?.str("strokeCap")?.contains("ARROW") == true || ends[net.style[it]]?.str("strokeCap") == "TRIANGLE_FILLED" } else null
        if (arrows != null && arrows.any { it }) {
            val v = net!!; fun p(i: Int, t: Int, k: Int) = Pt(v.v[i * 2] * kx, v.v[i * 2 + 1] * ky, ox = if (k == 0) v.s[0][t] * kx else 0f, oy = if (k == 0) v.s[0][t + 1] * ky else 0f, ix = if (k == 1) v.s[0][t] * kx else 0f, iy = if (k == 1) v.s[0][t + 1] * ky else 0f, m = if (v.s[0][t] != 0f || v.s[0][t + 1] != 0f) 2 else 0)
            var pts = listOf(p(v.from[0], 0, 0), p(v.to[0], 2, 1))
            if (flipX) pts = pts.map { it.copy(x = w - it.x, ix = -it.ix, ox = -it.ox) }; if (flipY) pts = pts.map { it.copy(y = h - it.y, iy = -it.iy, oy = -it.oy) }
            return n.copy(type = NodeType.PATH, points = pts, closed = false, arrowStart = arrows[0], arrowEnd = arrows[1], fills = emptyList(), cornerRadius = 0f, cornerRadii = emptyList())
        }
        val shut = segs.any { it.k == 4 } || n.fills.any { it.visible }
        return n.copy(type = NodeType.PATH, segs = segs.mirrored(flipX, flipY, w, h), closed = shut, evenOdd = evenOdd, cornerRadius = 0f, cornerRadii = emptyList(), fills = if (shut) n.fills else emptyList()).squared()
    }

    /** A drawing whose parts are painted differently (Figma's paint bucket): a group of them, the lines on top. */
    private fun patches(n: Node, f: Fields, say: Say, w: Float, h: Float, flipX: Boolean, flipY: Boolean, mode: String?, out: MutableList<Node>): Boolean {
        val parts = f.list("fillGeometry")
        val looks = f.rec("vectorData")?.list("styleOverrideTable").orEmpty().filter { it["fillPaints"] != null || it.rec("styleIdForFill") != null }.associateBy { it.int("styleID") ?: 0 }
        if (looks.isEmpty() || parts.none { (it.int("styleID") ?: 0) in looks }) return false
        fun shape(name: String, segs: List<Seg>, fills: List<Fill>, strokes: List<StrokeStyle>, evenOdd: Boolean, closed: Boolean) = Node(
            newId(), NodeType.PATH, name, n.id, n.x, n.y, n.w, n.h, rotation = n.rotation, segs = segs.mirrored(flipX, flipY, w, h), closed = closed, evenOdd = evenOdd, fills = fills, strokes = strokes,
        ).squared()
        out += n.copy(type = NodeType.GROUP, fills = emptyList(), strokes = emptyList(), cornerRadius = 0f, cornerRadii = emptyList())
        for (p in parts) {
            val look = looks[p.int("styleID") ?: 0]
            val fills = if (look == null) say.fills else (look.style("styleIdForFill", "inheritFillStyleID")?.list("fillPaints")?.ifEmpty { null } ?: look.list("fillPaints")).mapNotNull { paint(it, w, h, mode) }
            val segs = commands(p.int("commandsBlob"))
            if (segs.isNotEmpty() && fills.any { it.visible }) out += shape("Fill", segs, fills, emptyList(), p.str("windingRule") == "ODD", true)
        }
        if (n.strokes.any { it.visible }) {
            val size = f.rec("vectorData")?.rec("normalizedSize")
            val lines = network(f.rec("vectorData")?.int("vectorNetworkBlob"))?.chains(size?.num("x")?.takeIf { it > 0f }?.let { w / it } ?: 1f, size?.num("y")?.takeIf { it > 0f }?.let { h / it } ?: 1f)
            if (!lines.isNullOrEmpty()) out += shape("Lines", lines, emptyList(), n.strokes, false, lines.any { it.k == 4 })
        }
        return true
    }

    private fun List<Seg>.mirrored(x: Boolean, y: Boolean, w: Float, h: Float): List<Seg> =
        if (!x && !y) this else map { s -> s.copy(p = s.p.mapIndexed { i, v -> if (i % 2 == 0) (if (x) w - v else v) else if (y) h - v else v }) }

    /** A straight line has no height in Figma: here a layer has some size, or it couldn't be touched. */
    private fun Node.squared(): Node = if (w > 0.01f && h > 0.01f) this else copy(w = max(w, 0.01f), h = max(h, 0.01f))

    private fun line(n: Node, f: Fields, m: Mat, len: Float): Node {
        val ax = m.x(0.0, 0.0).toFloat(); val ay = m.y(0.0, 0.0).toFloat(); val bx = m.x(len.toDouble(), 0.0).toFloat(); val by = m.y(len.toDouble(), 0.0).toFloat()
        val l = min(ax, bx); val t = min(ay, by)
        val cap = f.str("strokeCap").orEmpty()
        val arrow = "ARROW" in cap || cap == "TRIANGLE_FILLED"
        // (a line's stroke stands on one side of it when it isn't centred)
        val s = n.strokes.map { it.copy(align = 0) }
        val off = if (f.str("strokeAlign") == "OUTSIDE" || f.str("strokeAlign") == "INSIDE") (s.firstOrNull()?.width ?: 0f) / 2f * (if (f.str("strokeAlign") == "OUTSIDE") -1f else 1f) else 0f
        val k = hypot(bx - ax, by - ay).coerceAtLeast(0.001f); val nx = -(by - ay) / k * off; val ny = (bx - ax) / k * off
        return n.copy(type = NodeType.LINE, x = l + nx, y = t + ny, w = abs(bx - ax), h = abs(by - ay), rotation = 0f, points = listOf(Pt(ax - l, ay - t), Pt(bx - l, by - t)), strokes = s, fills = emptyList(), arrowStart = arrow, arrowEnd = arrow, cornerRadius = 0f)
    }

    // ------------------------------------------------------------------ texts

    private fun weightOf(style: String): Pair<Int, Boolean> = (app.maket.editor.FontFile.weightOf(style) ?: 400) to app.maket.editor.FontFile.italicOf(style)

    /** A family as this app knows it: Apple's and Samsung's go by their one name, a built-in face has none. */
    private fun family(name: String?): String? = when {
        name.isNullOrBlank() -> null
        name.startsWith("SF Pro") -> if ("Rounded" in name) "SF Pro Rounded" else "SF Pro"
        name.startsWith("SF Compact") -> "SF Compact"
        name == "Google Sans" || name == "Google Sans Text" || name == "Google Sans Flex" || name == "Product Sans" -> null
        name == "SamsungOneUI" || name.startsWith("One UI Sans") -> app.maket.editor.ONE_FONT
        else -> name
    }

    /** The face that stands in for a family nobody has: of the same sort. */
    private fun kind(name: String?): FontKind = when {
        name == null || name.startsWith("Google Sans") || name == "Product Sans" -> FontKind.SANS
        Regex("mono|code|courier|consol|menlo", RegexOption.IGNORE_CASE).containsMatchIn(name) -> FontKind.MONO
        Regex("serif|times|georgia|garamond|playfair|merriweather|new york|baskerville|lora|bodoni|didot|caslon", RegexOption.IGNORE_CASE).containsMatchIn(name) && !Regex("sans", RegexOption.IGNORE_CASE).containsMatchIn(name) -> FontKind.SERIF
        else -> if (app.maket.platform.isDesktopPlatform) FontKind.SANS else FontKind.ROBOTO
    }

    private fun spacing(v: Fields?, size: Float): Float = v?.let { n -> val x = n.num("value") ?: 0f; if (n.str("units") == "PIXELS") x else if (n.str("units") == "PERCENT") x / 100f * size else x * size } ?: 0f

    private fun text(n: Node, f: Fields, say: Say, flipX: Boolean, flipY: Boolean): Node {
        // A text style says what it says; the rest, and texts without one, is their own
        val style = f.style("styleIdForText", "inheritTextStyleID")
        val t = if (style == null) f else Over(f, listOf(TextLook(style)))
        val size = (t.tied("FONT_SIZE", say.mode) ?: t.num("fontSize") ?: 14f).coerceIn(1f, 5000f)
        val name = t.rec("fontName")
        val (weight, italic) = weightOf(name?.str("style").orEmpty())
        val fam = family((t.rec("variableConsumptionMap")?.list("entries")?.firstOrNull { it.str("variableField") == "FONT_FAMILY" }?.rec("variableData")?.rec("value")?.rec("alias")?.target()?.let { value(it, say.mode) as? String }) ?: name?.str("family"))
        fam?.let { families += it }
        val said = f.rec("textData")
        val derived = f.rec("derivedTextData")
        val raw = said?.str("characters").orEmpty()
        val auto = f.str("textAutoResize") ?: "NONE"
        val natural = derived?.list("fontMetaData")?.firstOrNull()?.num("fontLineHeight")
        val lh = t.rec("lineHeight")
        val line = when (lh?.str("units")) {
            "PIXELS" -> t.tied("LINE_HEIGHT", say.mode) ?: lh.num("value") ?: 0f
            "RAW" -> (lh.num("value") ?: 0f) * size
            "PERCENT" -> (lh.num("value") ?: 100f).let { p -> if (natural != null && natural > 0.5f) natural * size * p / 100f else if (abs(p - 100f) < 0.01f) 0f else 1.2f * size * p / 100f }
            else -> 0f
        }
        // Figma puts lines on whole pixels: how high they came out is in the size of the text itself
        val rows = derived?.list("baselines")?.size ?: 0
        val apart = (t.num("paragraphSpacing") ?: 0f).takeIf { it >= 1f && '\n' in raw } ?: 0f
        val each = if (rows > 0 && auto != "NONE" && f.str("leadingTrim") != "CAP_HEIGHT" && (derived?.num("truncationStartIndex") ?: -1f) < 0f) (n.h - apart * raw.count { it == '\n' }) / rows else 0f
        val lines = if (each > 0f && (line <= 0f && each < size * 2.2f && each > size * 0.8f || line > 0f && abs(each - line) < 1.05f)) each else line
        val (text, spans) = runs(raw, said, t, n, say, size, weight, italic, fam)
        var out = n.copy(
            type = NodeType.TEXT, text = text, spans = spans, paragraphGap = apart, maxLines = if (f.str("textTruncation") == "ENDING" && auto != "WIDTH_AND_HEIGHT") (f.int("maxLines") ?: rows).coerceAtLeast(1) else 0, fontSize = size, fontWeight = weight, italic = italic, fontFamily = fam, font = kind(name?.str("family")),
            textAlign = when (f.str("textAlignHorizontal")) { "CENTER" -> TextAlignment.CENTER; "RIGHT" -> TextAlignment.RIGHT; else -> TextAlignment.LEFT },
            letterSpacing = t.tied("LETTER_SPACING", say.mode) ?: spacing(t.rec("letterSpacing"), size), lineHeight = lines,
            textDecoration = when (t.str("textDecoration")) { "UNDERLINE" -> 1; "STRIKETHROUGH" -> 2; else -> 0 },
            textCase = when (t.str("textCase")) { "UPPER" -> 1; "LOWER" -> 2; "TITLE" -> 3; else -> 0 },
            autoWidth = auto == "WIDTH_AND_HEIGHT", flipX = flipX, flipY = flipY, cornerRadius = 0f, cornerRadii = emptyList(),
        )
        // "Cap height to baseline": the box holds only the letters themselves. One line of that height stands just so; more of them are let out of the box
        if (f.str("leadingTrim") == "CAP_HEIGHT") {
            if (rows <= 1) return out.copy(lineHeight = if (n.h > 1f) n.h else out.lineHeight)
            val whole = rows * (if (out.lineHeight > 0f) out.lineHeight else size * 1.2f)
            val up = (whole - n.h) / 2f
            if (stackAround != null && !n.absolute && n.rotation == 0f) {
                val box = n.copy(id = newId(), type = NodeType.FRAME, fills = emptyList(), strokes = emptyList(), effects = emptyList(), cornerRadius = 0f, cornerRadii = emptyList(), clip = false, propText = null, isMask = false)
                boxed = fillIn(box, f, stackAround)
                return out.copy(parentId = box.id, y = n.y - up, h = whole, propVisible = null, constraintH = if (auto == "WIDTH_AND_HEIGHT") 0 else 2)
            }
            return out.within(n, whole, 0f)
        }
        // The lines take less than the box: where they stand in it is the box's alignment
        val tall = derived?.list("baselines")?.takeIf { it.isNotEmpty() }?.let { b -> val step = if (out.lineHeight > 0f) out.lineHeight else size * 1.2f; b.size * step + apart * raw.count { it == '\n' } }
        val down = when (f.str("textAlignVertical")) { "CENTER" -> 0.5f; "BOTTOM" -> 1f; else -> 0f }
        if (auto == "NONE" && tall != null && abs(n.h - tall) > 1.5f) {
            if (stackAround != null && !n.absolute && n.rotation == 0f && n.h > tall) {
                val box = n.copy(id = newId(), type = NodeType.FRAME, fills = emptyList(), strokes = emptyList(), effects = emptyList(), cornerRadius = 0f, cornerRadii = emptyList(), clip = false, propText = null, isMask = false,
                    layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 0f, 0f, LayoutAlign.START, hug = false, justify = if (down == 0.5f) LayoutAlign.CENTER else if (down == 1f) LayoutAlign.END else LayoutAlign.START))
                boxed = fillIn(box, f, stackAround)
                out = out.copy(parentId = box.id, y = n.y + (n.h - tall) * down, h = tall, fillW = true, propVisible = null)
            } else out = out.within(n, tall, (n.h - tall) * (down - 0.5f))
        }
        return out
    }

    /** This text [h] high, its middle [down] below that of the box [n] it was in, turned as it is. */
    private fun Node.within(n: Node, h: Float, down: Float): Node {
        val a = n.rotation * PI.toFloat() / 180f; val c = n.center(); val d = if (flipY) -down else down
        return copy(x = c.x - sin(a) * d - w / 2f, y = c.y + cos(a) * d - h / 2f, h = h)
    }

    /** Of a text style only what makes letters look as they do: its name, size and paint aren't the layer's. */
    private class TextLook(val s: Fields) : Fields() {
        override fun get(name: String): Any? = when (name) { "fontSize", "fontName", "lineHeight", "letterSpacing", "textCase", "textDecoration", "variableConsumptionMap", "paragraphSpacing" -> s[name]; else -> null }
    }

    /** The words with their marks (lists have none of their own in the text), and the parts that look different. */
    private fun runs(raw: String, said: Fields?, t: Fields, n: Node, say: Say, size: Float, weight: Int, italic: Boolean, fam: String?): Pair<String, List<TextSpan>> {
        val table = said?.list("styleOverrideTable").orEmpty().associateBy { it.int("styleID") ?: 0 }
        val ids = said?.values("characterStyleIDs").orEmpty()
        fun span(o: Fields?): TextSpan? {
            if (o == null) return null
            val st = o.style("styleIdForText", "inheritTextStyleID")
            val e = if (st == null) o else Over(o, listOf(TextLook(st)))
            val fn = e.rec("fontName")
            val (w, i) = fn?.let { weightOf(it.str("style").orEmpty()) } ?: (null to null)
            val sz = e.num("fontSize")
            val fa = fn?.str("family")?.let { family(it) }
            fa?.let { families += it }
            val paints = o.style("styleIdForFill", "inheritFillStyleID")?.list("fillPaints")?.ifEmpty { null } ?: o.list("fillPaints")
            val c = paints.firstOrNull { it.flag("visible") != false }?.let { paint(it, n.w, n.h, say.mode) }?.let { p -> if (p.type == FillType.SOLID) p.color else p.stops.firstOrNull()?.color }
            return TextSpan(
                0, 0, weight = w?.takeIf { it != weight }, italic = i?.takeIf { it != italic }, size = sz?.takeIf { it != size }, color = c?.takeIf { it != n.fills.firstOrNull()?.color },
                decoration = o.str("textDecoration")?.let { when (it) { "UNDERLINE" -> 1; "STRIKETHROUGH" -> 2; else -> 0 } }?.takeIf { it != when (t.str("textDecoration")) { "UNDERLINE" -> 1; "STRIKETHROUGH" -> 2; else -> 0 } },
                family = if (fn?.str("family") != null && fa != fam) fa else null, font = if (fn?.str("family") != null && fa == null && fam != null) FontKind.SANS else null,
                spacing = e.rec("letterSpacing")?.let { spacing(it, sz ?: size) }?.takeIf { abs(it - spacing(t.rec("letterSpacing"), size)) > 0.001f },
            ).takeIf { !it.isPlain }
        }
        val looks = HashMap<Int, TextSpan?>()
        // Lists: a mark in front of each of their lines
        val lines = said?.list("lines").orEmpty()
        val marks = lines.any { it.str("lineType").let { k -> k == "UNORDERED_LIST" || k == "ORDERED_LIST" || k == "CHECKLIST" } }
        val text = StringBuilder()
        val place = IntArray(raw.length + 1)
        val out = ArrayList<TextSpan>()
        if (marks) {
            var at = 0; val count = IntArray(12)
            raw.split('\n').forEachIndexed { i, l ->
                val info = lines.getOrNull(i); val deep = (info?.int("indentationLevel") ?: 0).coerceIn(0, 11)
                if (i > 0) { place[at - 1] = text.length; text.append('\n') }
                val kind = info?.str("lineType")
                if (kind == "ORDERED_LIST") { if (info.flag("isFirstLineOfList") == true) count[deep] = info.int("listStartOffset") ?: 0; count[deep]++; text.append("   ".repeat((deep - 1).coerceAtLeast(0))).append("${count[deep]}. ") }
                else if (kind == "UNORDERED_LIST" || kind == "CHECKLIST") text.append("   ".repeat((deep - 1).coerceAtLeast(0))).append("• ")
                // The words of a list begin one and a half letters' size in
                if (kind == "UNORDERED_LIST" || kind == "CHECKLIST") out += TextSpan(text.length - 2, text.length, spacing = size * 0.38f) else if (kind == "ORDERED_LIST") out += TextSpan(text.length - 2, text.length, spacing = size * 0.2f)
                else count.fill(0)
                for (c in l) { place[at++] = text.length; text.append(c) }
                at++
            }
            place[raw.length] = text.length
        } else { text.append(raw); for (i in 0..raw.length) place[i] = i }
        var i = 0
        while (i < ids.size && i < raw.length) {
            val id = (ids[i] as? Number)?.toInt() ?: 0
            var j = i; while (j < ids.size && j < raw.length && ((ids[j] as? Number)?.toInt() ?: 0) == id) j++
            if (id != 0) looks.getOrPut(id) { span(table[id]) }?.let { out += it.copy(start = place[i], end = if (j >= raw.length) text.length else place[j]) }
            i = j
        }
        // The whole text in one look: it is simply how the text looks
        return text.toString() to out
    }

    // ------------------------------------------------------------------ components, styles, variables

    private fun props(f: Fields): List<CompProp> = f.list("componentPropDefs").filter { it.flag("isDeleted") != true && it.id("parentPropDefId") == null }.sortedBy { it.str("sortPosition").orEmpty() }.mapNotNull { d ->
        val type = when (d.str("type")) { "BOOL" -> CompPropType.BOOLEAN; "TEXT" -> CompPropType.TEXT; "INSTANCE_SWAP" -> CompPropType.SWAP; else -> return@mapNotNull null }
        CompProp(d.id("id") ?: return@mapNotNull null, d.str("name").orEmpty().ifBlank { type.name.lowercase() }, type)
    }

    private val usedVars = LinkedHashSet<String>()

    private fun variables(): Pair<List<VarMode>, List<ColorVar>> {
        val c = main ?: return emptyList<VarMode>() to emptyList()
        val modes = c.modes.map { VarMode("fv${it.first}", it.second) }
        val list = file.records.filter { r ->
            r.str("type") == "VARIABLE" && r.str("variableResolvedType") == "COLOR" && r.str("phase") != "REMOVED" && r.flag("isSoftDeleted") != true &&
                (r.id() in usedVars || r.str("sourceLibraryKey") == null && r.flag("internalOnly") != true)
        }.sortedWith(compareBy({ setOf(it) != c.id }, { it.str("sortPosition").orEmpty() }))
        val vars = list.mapNotNull { r ->
            val values = c.modes.mapNotNull { (m, _) -> (value(r, m) as? Fields)?.let { "fv$m" to color(it) } }.toMap()
            if (values.isEmpty()) null else ColorVar("fv${r.id()}", r.str("name")?.ifBlank { null } ?: "Color", values)
        }
        return if (vars.isEmpty()) emptyList<VarMode>() to emptyList() else modes to vars
    }

    private fun styles(): List<SavedStyle> = file.records.filter { r ->
        r.str("styleType").let { it == "FILL" || it == "TEXT" || it == "EFFECT" } && r.str("phase") != "REMOVED" && r.flag("isSoftDeleted") != true && r.flag("isSoftDeletedStyle") != true && r.str("sourceLibraryKey").isNullOrEmpty()
    }.sortedBy { it.str("sortPosition").orEmpty() }.take(400).mapNotNull { r ->
        val name = r.str("name")?.ifBlank { null } ?: return@mapNotNull null
        val say = Say(r, 100f, 100f, main?.modes?.firstOrNull()?.first)
        val look = Node("style", NodeType.RECT, name, w = 100f, h = 100f)
        when (r.str("styleType")) {
            "FILL" -> if (say.fills.isEmpty()) null else SavedStyle(newId(), name, look.copy(fills = say.fills))
            "EFFECT" -> if (say.effects.isEmpty()) null else SavedStyle(newId(), name, look.copy(effects = say.effects))
            else -> SavedStyle(newId(), name, text(look.copy(fills = emptyList()), r, say, false, false).also { boxed = null })
        }
    }

    // ------------------------------------------------------------------ prototype

    private fun overlay(f: Fields): OverlaySettings? {
        if (f.str("overlayPositionType") == null && f.rec("overlayBackgroundAppearance") == null && f.str("overlayBackgroundInteraction") == null) return null
        return OverlaySettings(
            position = OverlayPos.entries.firstOrNull { it.name == f.str("overlayPositionType") } ?: OverlayPos.CENTER,
            closeOutside = f.str("overlayBackgroundInteraction") == "CLOSE_ON_CLICK_OUTSIDE",
            background = f.rec("overlayBackgroundAppearance")?.takeIf { it.str("backgroundType") == "SOLID_COLOR" }?.rec("backgroundColor")?.let { color(it) } ?: 0L,
        )
    }

    private fun interactions(f: Fields): List<Reaction> {
        val out = ArrayList<Reaction>()
        for (i in f.list("prototypeInteractions")) {
            if (i.flag("isDeleted") == true) continue
            val e = i.rec("event")
            val trigger = when (e?.str("interactionType")) {
                "ON_CLICK" -> ProtoTrigger.TAP; "AFTER_TIMEOUT" -> ProtoTrigger.AFTER_DELAY; "ON_HOVER" -> ProtoTrigger.HOVER; "ON_PRESS" -> ProtoTrigger.PRESS; "DRAG" -> ProtoTrigger.DRAG
                "MOUSE_DOWN" -> ProtoTrigger.TOUCH_DOWN; "MOUSE_UP" -> ProtoTrigger.TOUCH_UP; "MOUSE_ENTER", "MOUSE_IN" -> ProtoTrigger.MOUSE_ENTER; "MOUSE_LEAVE", "MOUSE_OUT" -> ProtoTrigger.MOUSE_LEAVE
                "ON_MEDIA_END" -> ProtoTrigger.VIDEO_END; "ON_KEY_DOWN" -> ProtoTrigger.KEY; else -> continue
            }
            for (a in i.list("actions")) {
                val to = a.id("transitionNodeID")
                val action = when (a.str("connectionType")) {
                    "BACK" -> ProtoAction.BACK; "CLOSE" -> ProtoAction.CLOSE_OVERLAY; "URL" -> ProtoAction.OPEN_URL
                    "INTERNAL_NODE" -> when (a.str("navigationType")) { "OVERLAY" -> ProtoAction.OPEN_OVERLAY; "SWAP" -> ProtoAction.SWAP_OVERLAY; "SWAP_STATE" -> ProtoAction.CHANGE_TO; "SCROLL_TO" -> ProtoAction.SCROLL_TO; else -> ProtoAction.NAVIGATE }
                    "UPDATE_MEDIA_RUNTIME" -> when (a.str("mediaAction")) { "PLAY" -> ProtoAction.VIDEO_PLAY; "PAUSE" -> ProtoAction.VIDEO_PAUSE; "TOGGLE_PLAY_PAUSE" -> ProtoAction.VIDEO_TOGGLE; "MUTE", "UNMUTE", "TOGGLE_MUTE_UNMUTE" -> ProtoAction.VIDEO_MUTE; else -> continue }
                    else -> continue
                }
                val needs = action == ProtoAction.NAVIGATE || action == ProtoAction.OPEN_OVERLAY || action == ProtoAction.SWAP_OVERLAY || action == ProtoAction.CHANGE_TO || action == ProtoAction.SCROLL_TO
                if (needs && to == null) continue
                val t = a.str("transitionType") ?: "INSTANT_TRANSITION"
                // From the left means: moving to the right
                val dir = when { t.endsWith("FROM_LEFT") || t.endsWith("TO_RIGHT") -> ProtoDir.RIGHT; t.endsWith("FROM_TOP") || t.endsWith("TO_BOTTOM") -> ProtoDir.DOWN; t.endsWith("FROM_BOTTOM") || t.endsWith("TO_TOP") -> ProtoDir.UP; else -> ProtoDir.LEFT }
                val curve = a.values("easingFunction").mapNotNull { (it as? Number)?.toFloat() }
                out += Reaction(
                    trigger, action, target = to?.let { "fig:$it" }, url = a.str("connectionURL").orEmpty(),
                    anim = when { t == "INSTANT_TRANSITION" -> ProtoAnim.INSTANT; t == "DISSOLVE" || t == "FADE" -> ProtoAnim.DISSOLVE; t == "SMART_ANIMATE" || t == "MAGIC_MOVE" || t == "SCROLL_ANIMATE" -> ProtoAnim.SMART
                        t.startsWith("PUSH") -> ProtoAnim.PUSH; t.startsWith("SLIDE_OUT") -> ProtoAnim.SLIDE_OUT; t.startsWith("MOVE_OUT") -> ProtoAnim.MOVE_OUT; t.startsWith("SLIDE") -> ProtoAnim.SLIDE_IN; else -> ProtoAnim.MOVE_IN },
                    dir = dir, duration = ((a.num("transitionDuration") ?: 0.3f) * 1000f).roundToInt().coerceIn(0, 20_000),
                    easing = when (a.str("easingType")) { "IN_CUBIC", "EASE_IN" -> ProtoEasing.EASE_IN; "INOUT_CUBIC" -> ProtoEasing.EASE_IN_OUT; "LINEAR" -> ProtoEasing.LINEAR; "IN_BACK_CUBIC" -> ProtoEasing.EASE_IN_BACK; "OUT_BACK_CUBIC" -> ProtoEasing.EASE_OUT_BACK
                        "INOUT_BACK_CUBIC" -> ProtoEasing.EASE_IN_OUT_BACK; "CUSTOM_CUBIC" -> ProtoEasing.CUSTOM_BEZIER; "GENTLE_SPRING", "SPRING" -> ProtoEasing.GENTLE; "SPRING_PRESET_ONE" -> ProtoEasing.QUICK; "SPRING_PRESET_TWO" -> ProtoEasing.BOUNCY; "SPRING_PRESET_THREE" -> ProtoEasing.SLOW
                        "CUSTOM_SPRING" -> ProtoEasing.CUSTOM_SPRING; else -> ProtoEasing.EASE_OUT },
                    bezier = if (a.str("easingType") == "CUSTOM_CUBIC" && curve.size >= 4) curve.take(4) else emptyList(),
                    // (Figma: mass, stiffness, damping; here: stiffness, damping, mass)
                    spring = if (a.str("easingType") == "CUSTOM_SPRING" && curve.size >= 3) listOf(curve[1], curve[2], curve[0]) else emptyList(),
                    delay = ((e.num("transitionTimeout") ?: 0.8f) * 1000f).roundToInt().coerceIn(1, 60_000), smartMatch = a.flag("transitionShouldSmartAnimate") == true,
                )
            }
        }
        return out
    }

    /** Names of layers in the file are changed for those of the layers made; what leads nowhere goes. */
    private fun finish(n: Node): Node {
        var out = n
        if (n.mainId?.startsWith("fig:") == true) out = out.copy(mainId = made[n.mainId.removePrefix("fig:")], propValues = n.propValues.mapNotNull { (k, v) -> if (v.startsWith("guid:")) made[v.removePrefix("guid:")]?.let { k to it } else k to v }.toMap())
        if (out.mainId == null && out.propValues.isNotEmpty()) out = out.copy(propValues = emptyMap())
        if (n.interactions.isNotEmpty()) out = out.copy(interactions = n.interactions.mapNotNull { r -> val t = r.target ?: return@mapNotNull r; made[t.removePrefix("fig:")]?.let { r.copy(target = it) } })
        return out
    }

    private companion object {
        /** Records that aren't layers. */
        val OUTSIDE = setOf(null, "NONE", "DOCUMENT", "CANVAS", "VARIABLE", "VARIABLE_SET", "VARIABLE_OVERRIDE", "BRUSH", "CODE_LIBRARY", "CODE_FILE", "CODE_COMPONENT", "SLICE", "MANAGED_STRING", "KEYFRAME", "KEYFRAME_TRACK", "MODULE", "SECTION_OVERLAY", "BINARY_FILE", "ANIMATION_PRESET_INSTANCE", "CUSTOM_EFFECT_INSTANCE")
    }
}
