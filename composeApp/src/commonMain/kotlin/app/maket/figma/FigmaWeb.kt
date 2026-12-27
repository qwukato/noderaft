// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

import app.maket.model.Seg
import app.maket.platform.appDataDir
import app.maket.platform.httpAsk
import app.maket.platform.httpGet
import app.maket.platform.readTextFile
import app.maket.platform.writeTextFile
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

/** Why a design couldn't be fetched, in words for the person. */
class FigmaRefusal(val say: String) : Exception(say)

/** Designs by their links, from Figma's own web service, with the key the person made there. */
object FigmaWeb {
    private val file get() = appDataDir() + "/figma.txt"

    /** The person's key (Figma: Settings → Security → Personal access tokens); it stays on this device. */
    var key: String
        get() = kept ?: (runCatching { readTextFile(file)?.trim() }.getOrNull().orEmpty().also { kept = it })
        set(v) { kept = v.trim(); runCatching { writeTextFile(file, v.trim()) } }
    private var kept: String? = null

    /** A link to a design: its key and the layer it points at. */
    class Link(val file: String, val node: String?, val name: String)

    fun link(s: String): Link? {
        val m = Regex("figma\\.com/(?:file|design|proto|board|slides|community/file|make)/([A-Za-z0-9]{10,})(?:/branch/([A-Za-z0-9]{10,}))?(?:/([^?#\\s]*))?").find(s) ?: return null
        val node = Regex("[?&]node-id=([0-9A-Za-z%:;-]+)").find(s)?.groupValues?.get(1)?.replace("%3A", ":", ignoreCase = true)?.replace('-', ':')?.takeIf { Regex("I?\\d+:\\d+(;\\d+:\\d+)*").matches(it) }
        val name = m.groupValues[3].replace('-', ' ').replace(Regex("(%[0-9A-Fa-f]{2})+")) { r -> runCatching { r.value.split('%').drop(1).map { it.toInt(16).toByte() }.toByteArray().decodeToString() }.getOrDefault("") }.trim()
        return Link(m.groupValues[2].ifEmpty { m.groupValues[1] }, node, name)
    }

    private suspend fun ask(path: String): ByteArray {
        val (code, b) = httpAsk("https://api.figma.com/v1/$path", mapOf("X-Figma-Token" to key, "Accept" to "application/json"))
            ?: throw FigmaRefusal(tr("Figma doesn’t answer. Check the internet.", "Figma не отвечает. Проверьте интернет."))
        if (code in 200..299) return b
        throw FigmaRefusal(when (code) {
            400 -> tr("Figma doesn’t take this link.", "Figma не принимает эту ссылку.")
            401, 403 -> if ("expired" in b.decodeToString().lowercase()) tr("The Figma key has expired: make a new one.", "Срок ключа Figma истёк: сделайте новый.")
                else tr("Figma doesn’t let this key in: it’s wrong, it has no right to read files, or this account can’t open the design.", "Figma не пускает с этим ключом: он неверный, без права читать файлы, или этот аккаунт не видит дизайн.")
            404 -> tr("There is no such design in Figma.", "Такого дизайна в Figma нет.")
            429 -> tr("Figma asks to wait: too many requests. Try again in a minute.", "Figma просит подождать: слишком много запросов. Попробуйте через минуту.")
            else -> tr("Figma answered with error $code.", "Figma ответила ошибкой $code.")
        })
    }

    /** The design behind [l], pictures and all; [onlyNode]: just the layer the link points at. */
    suspend fun fetch(l: Link, onlyNode: Boolean, progress: (String) -> Unit): FigmaFile = withContext(Dispatchers.Default) {
        progress(tr("Asking Figma for the design…", "Берём дизайн из Figma…"))
        val b = ask(if (onlyNode && l.node != null) "files/${l.file}/nodes?ids=${l.node.replace(";", "%3B").replace(":", "%3A")}&geometry=paths" else "files/${l.file}?geometry=paths")
        progress(tr("Reading the layers…", "Читаем слои…"))
        val root = Json.parseToJsonElement(b.decodeToString()) as JsonObject
        val said = (root["name"] as? JsonPrimitive)?.contentOrNull.orEmpty().ifBlank { l.name }
        val top = root["document"] as? JsonObject ?: (root["nodes"] as? JsonObject)?.values?.firstNotNullOfOrNull { (it as? JsonObject)?.get("document") as? JsonObject } ?: throw FigmaRefusal(tr("There is nothing behind this link.", "По этой ссылке ничего нет."))
        val made = FigmaJson().file(said, top)
        val images = pictures(l.file, made.hashes, progress)
        FigmaFile(made.file.name, made.file.records, made.file.blobs, images, made.file.piece, whole = true)
    }

    /** The pictures of design [file] called [hashes], by those names. */
    suspend fun pictures(file: String, hashes: Set<String>, progress: (String) -> Unit = {}): Map<String, ByteArray> {
        if (hashes.isEmpty()) return emptyMap()
        val urls = ((Json.parseToJsonElement(ask("files/$file/images").decodeToString()) as? JsonObject)?.get("meta") as? JsonObject)?.get("images") as? JsonObject ?: return emptyMap()
        val gate = Semaphore(6); var got = 0
        return coroutineScope {
            hashes.mapNotNull { h -> (urls[h] as? JsonPrimitive)?.contentOrNull?.let { h to it } }.map { (h, u) ->
                async { gate.withPermit { httpGet(u) }?.let { b -> got++; progress(tr("Pictures: $got of ${hashes.size}", "Картинки: $got из ${hashes.size}")); h to b } }
            }.mapNotNull { it.await() }.toMap()
        }
    }
}

/** What Figma's web service says of a design, told the way its files say it: the same reader takes both. */
internal class FigmaJson {
    private val records = ArrayList<Fields>()
    private val blobs = ArrayList<ByteArray>()
    val hashes = LinkedHashSet<String>()
    lateinit var file: FigmaFile
        private set
    private var fresh = 1

    /** Its layers inside instances are called "I1:2;3:4", which isn't a number pair. */
    private val numbers = HashMap<String, Fields>()
    private fun guid(id: String): Fields = numbers.getOrPut(id) {
        val p = id.split(':')
        val a = p.getOrNull(0)?.toIntOrNull(); val b = p.getOrNull(1)?.toIntOrNull()
        if (p.size == 2 && a != null && b != null) Made(mapOf("sessionID" to a, "localID" to b)) else Made(mapOf("sessionID" to 900_000_000, "localID" to fresh++))
    }

    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray).orEmpty()
    private fun JsonObject.s(k: String) = (get(k) as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.f(k: String) = (get(k) as? JsonPrimitive)?.floatOrNull
    private fun JsonObject.b(k: String) = (get(k) as? JsonPrimitive)?.booleanOrNull
    private fun made(vararg p: Pair<String, Any?>) = Made(p.filter { it.second != null }.toMap())

    fun file(name: String, top: JsonObject): FigmaJson {
        if (top.s("type") == "DOCUMENT") {
            records += made("guid" to guid("0:0"), "type" to "DOCUMENT", "name" to "Document")
            top["children"].arr().forEachIndexed { i, c -> c.obj()?.let { node(it, guid("0:0"), i) } }
        } else {
            records += made("guid" to guid("0:0"), "type" to "DOCUMENT", "name" to "Document")
            if (top.s("type") == "CANVAS") node(top, guid("0:0"), 0) else {
                records += made("guid" to guid("0:1"), "type" to "CANVAS", "name" to "Page 1", "parentIndex" to made("guid" to guid("0:0"), "position" to "a"))
                node(top, guid("0:1"), 0, alone = true)
            }
        }
        file = FigmaFile(name, records, blobs, emptyMap(), whole = true)
        return this
    }

    private fun place(i: Int) = i.toString().padStart(7, '0')

    private fun matrix(a: JsonElement?): Fields? = a.arr().takeIf { it.size >= 2 }?.map { r -> r.arr().map { (it as? JsonPrimitive)?.floatOrNull ?: 0f } }?.let { (x, y) ->
        made("m00" to x[0], "m01" to x[1], "m02" to x[2], "m10" to y[0], "m11" to y[1], "m12" to y[2])
    }

    private fun color(o: JsonObject?): Fields? = o?.let { made("r" to (it.f("r") ?: 0f), "g" to (it.f("g") ?: 0f), "b" to (it.f("b") ?: 0f), "a" to (it.f("a") ?: 1f)) }
    private fun xy(o: JsonObject?): Fields? = o?.let { made("x" to (it.f("x") ?: 0f), "y" to (it.f("y") ?: 0f)) }

    private fun mat(a: JsonElement?): Mat? = matrix(a)?.let { Mat.of(it) }

    /** [around]: the group the layer is in. The web says where its layers are in the frame around the group, the files say where they are in the group. */
    private fun node(o: JsonObject, parent: Fields, at: Int, alone: Boolean = false, around: Mat? = null) {
        val id = o.s("id") ?: return
        val type0 = o.s("type") ?: return
        val g = guid(id)
        val m = HashMap<String, Any?>(64)
        m["guid"] = g; m["parentIndex"] = made("guid" to parent, "position" to place(at)); m["name"] = o.s("name"); m["visible"] = o.b("visible"); m["locked"] = o.b("locked")
        m["type"] = when (type0) { "COMPONENT" -> "SYMBOL"; "COMPONENT_SET" -> "FRAME"; "RECTANGLE" -> "ROUNDED_RECTANGLE"; "GROUP" -> "GROUP"; else -> type0 }
        if (type0 == "COMPONENT_SET") m["isStateGroup"] = true
        m["opacity"] = o.f("opacity"); m["blendMode"] = o.s("blendMode")
        if (type0 == "CANVAS") {
            m["backgroundColor"] = color(o["backgroundColor"].obj()); m["prototypeBackgroundColor"] = null
            records += Made(m)
            o["flowStartingPoints"].arr().mapNotNull { it.obj() }.forEach { f -> f.s("nodeId")?.let { flows[it] = f.s("name") ?: "Flow" } }
            o["children"].arr().forEachIndexed { i, c -> c.obj()?.let { node(it, g, i) } }
            return
        }
        val box = o["absoluteBoundingBox"].obj()
        val size = o["size"].obj()
        m["size"] = xy(size) ?: made("x" to (box?.f("width") ?: 0f), "y" to (box?.f("height") ?: 0f))
        m["transform"] = if (alone) made("m00" to 1f, "m01" to 0f, "m02" to 0f, "m10" to 0f, "m11" to 1f, "m12" to 0f) else around?.inverse()?.let { a -> mat(o["relativeTransform"])?.let { a * it } }?.let { made("m00" to it.a.toFloat(), "m01" to it.c.toFloat(), "m02" to it.e.toFloat(), "m10" to it.b.toFloat(), "m11" to it.d.toFloat(), "m12" to it.f.toFloat()) } ?: matrix(o["relativeTransform"])
        flows[id]?.let { m["prototypeStartingPoint"] = made("name" to it) }
        fun side(s: String?) = when (s) { "LEFT", "TOP" -> "MIN"; "RIGHT", "BOTTOM" -> "MAX"; "LEFT_RIGHT", "TOP_BOTTOM" -> "STRETCH"; "CENTER" -> "CENTER"; "SCALE" -> "SCALE"; else -> null }
        o["constraints"].obj()?.let { m["horizontalConstraint"] = side(it.s("horizontal")); m["verticalConstraint"] = side(it.s("vertical")) }
        m["mask"] = o.b("isMask"); m["proportionsConstrained"] = o.b("preserveRatio")
        if (o.b("clipsContent") != true) m["frameMaskDisabled"] = true
        // Paint
        m["fillPaints"] = o["fills"].arr().mapNotNull { it.obj()?.let(::paint) }
        m["strokePaints"] = o["strokes"].arr().mapNotNull { it.obj()?.let(::paint) }
        m["strokeWeight"] = o.f("strokeWeight"); m["strokeAlign"] = o.s("strokeAlign"); m["strokeJoin"] = o.s("strokeJoin"); m["dashPattern"] = o["strokeDashes"].arr().map { (it as? JsonPrimitive)?.floatOrNull ?: 0f }
        m["strokeCap"] = when (val c = o.s("strokeCap")) { "LINE_ARROW" -> "ARROW_LINES"; "TRIANGLE_ARROW" -> "ARROW_EQUILATERAL"; "DIAMOND_FILLED", "TRIANGLE_FILLED", "CIRCLE_FILLED", "ROUND", "SQUARE" -> c; else -> null }
        o["individualStrokeWeights"].obj()?.let { w -> m["borderStrokeWeightsIndependent"] = true; m["borderTopWeight"] = w.f("top"); m["borderRightWeight"] = w.f("right"); m["borderBottomWeight"] = w.f("bottom"); m["borderLeftWeight"] = w.f("left") }
        m["cornerRadius"] = o.f("cornerRadius"); m["cornerSmoothing"] = o.f("cornerSmoothing")
        o["rectangleCornerRadii"].arr().map { (it as? JsonPrimitive)?.floatOrNull ?: 0f }.takeIf { it.size == 4 }?.let { c ->
            m["rectangleCornerRadiiIndependent"] = true; m["rectangleTopLeftCornerRadius"] = c[0]; m["rectangleTopRightCornerRadius"] = c[1]; m["rectangleBottomRightCornerRadius"] = c[2]; m["rectangleBottomLeftCornerRadius"] = c[3]
        }
        m["effects"] = o["effects"].arr().mapNotNull { it.obj()?.let(::effect) }
        // Auto layout
        o.s("layoutMode")?.takeIf { it != "NONE" }?.let { l ->
            m["stackMode"] = l; m["stackSpacing"] = o.f("itemSpacing") ?: 0f
            m["stackHorizontalPadding"] = o.f("paddingLeft") ?: 0f; m["stackVerticalPadding"] = o.f("paddingTop") ?: 0f; m["stackPaddingRight"] = o.f("paddingRight") ?: 0f; m["stackPaddingBottom"] = o.f("paddingBottom") ?: 0f
            m["stackPrimarySizing"] = if (o.s("primaryAxisSizingMode") == "FIXED") "FIXED" else "RESIZE_TO_FIT"; m["stackCounterSizing"] = if (o.s("counterAxisSizingMode") == "FIXED") "FIXED" else "RESIZE_TO_FIT"
            m["stackPrimaryAlignItems"] = o.s("primaryAxisAlignItems"); m["stackCounterAlignItems"] = o.s("counterAxisAlignItems")
            m["stackWrap"] = o.s("layoutWrap"); m["stackCounterSpacing"] = o.f("counterAxisSpacing"); m["bordersTakeSpace"] = o.b("strokesIncludedInLayout"); m["stackReverseZIndex"] = o.b("itemReverseZIndex")
        }
        m["stackChildPrimaryGrow"] = o.f("layoutGrow"); m["stackChildAlignSelf"] = o.s("layoutAlign")?.takeIf { it == "STRETCH" }; m["stackPositioning"] = o.s("layoutPositioning")
        val lows = o.f("minWidth") != null || o.f("minHeight") != null; val highs = o.f("maxWidth") != null || o.f("maxHeight") != null
        if (lows) m["minSize"] = made("value" to made("x" to o.f("minWidth"), "y" to o.f("minHeight")))
        if (highs) m["maxSize"] = made("value" to made("x" to o.f("maxWidth"), "y" to o.f("maxHeight")))
        m["scrollDirection"] = when (o.s("overflowDirection")) { "HORIZONTAL_SCROLLING" -> "HORIZONTAL"; "VERTICAL_SCROLLING" -> "VERTICAL"; "HORIZONTAL_AND_VERTICAL_SCROLLING" -> "BOTH"; else -> null }
        m["scrollBehavior"] = when (o.s("scrollBehavior")) { "FIXED" -> "FIXED_WHEN_CHILD_OF_SCROLLING_FRAME"; "STICKY_SCROLLS" -> "STICKY_SCROLLS"; else -> null }
        // Shapes: every one comes with its outline
        m["fillGeometry"] = outlines(o["fillGeometry"]); m["strokeGeometry"] = outlines(o["strokeGeometry"])
        o["arcData"].obj()?.let { a -> m["arcData"] = made("startingAngle" to a.f("startingAngle"), "endingAngle" to a.f("endingAngle"), "innerRadius" to a.f("innerRadius")) }
        if (type0 == "REGULAR_POLYGON" || type0 == "STAR") m["type"] = "VECTOR"
        if (type0 == "TEXT") text(o, m)
        // Components
        if (type0 == "INSTANCE") {
            o.s("componentId")?.let { m["symbolData"] = made("symbolID" to guid(it)) }
            m["componentPropAssignments"] = o["componentProperties"].obj()?.entries?.mapNotNull { (k, v) -> val p = v.obj() ?: return@mapNotNull null
                val value = when (p.s("type")) { "BOOLEAN" -> made("boolValue" to p.b("value")); "TEXT" -> made("textValue" to made("characters" to p.s("value"))); "INSTANCE_SWAP" -> p.s("value")?.let { made("guidValue" to guid(it)) }; else -> null } ?: return@mapNotNull null
                made("defID" to prop(k), "value" to value) }
        }
        m["componentPropDefs"] = o["componentPropertyDefinitions"].obj()?.entries?.mapIndexedNotNull { i, (k, v) -> val p = v.obj() ?: return@mapIndexedNotNull null
            made("id" to prop(k), "name" to k.substringBefore('#'), "sortPosition" to place(i), "type" to when (p.s("type")) { "BOOLEAN" -> "BOOL"; "TEXT" -> "TEXT"; "INSTANCE_SWAP" -> "INSTANCE_SWAP"; else -> "VARIANT" }) }
        m["componentPropRefs"] = o["componentPropertyReferences"].obj()?.entries?.mapNotNull { (k, v) -> val p = (v as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            made("defID" to prop(p), "componentPropNodeField" to when (k) { "visible" -> "VISIBLE"; "characters" -> "TEXT_DATA"; "mainComponent" -> "OVERRIDDEN_SYMBOL_ID"; else -> return@mapNotNull null }) }
        m["prototypeInteractions"] = o["interactions"].arr().mapNotNull { it.obj()?.let(::interaction) }
        records += Made(m.filterValues { it != null })
        // (a layer taken by itself stands at the beginning of the page: what is in it keeps its place in it)
        val group = if (type0 == "GROUP" || type0 == "BOOLEAN_OPERATION") mat(o["relativeTransform"]) else null
        o["children"].arr().forEachIndexed { i, c -> c.obj()?.let { node(it, g, i, around = group) } }
    }

    private val flows = HashMap<String, String>()
    private val props = HashMap<String, Fields>()
    private fun prop(name: String): Fields = props.getOrPut(name) { made("sessionID" to 900_000_001, "localID" to fresh++) }

    private fun paint(p: JsonObject): Fields? {
        val type = p.s("type") ?: return null
        val m = HashMap<String, Any?>()
        m["type"] = type; m["visible"] = p.b("visible"); m["opacity"] = p.f("opacity"); m["color"] = color(p["color"].obj())
        if (type.startsWith("GRADIENT")) {
            m["stops"] = p["gradientStops"].arr().mapNotNull { s -> s.obj()?.let { made("position" to it.f("position"), "color" to color(it["color"].obj())) } }
            // Three handles: the beginning, the end, and how wide it is at the beginning. The matrix leads from the layer to the gradient's own square
            val h = p["gradientHandlePositions"].arr().mapNotNull { it.obj() }.map { (it.f("x") ?: 0f).toDouble() to (it.f("y") ?: 0f).toDouble() }
            if (h.size >= 3) {
                val (a, b, c) = h
                val back = if (type == "GRADIENT_LINEAR") Mat(b.first - a.first, c.first - a.first, a.first - (c.first - a.first) / 2, b.second - a.second, c.second - a.second, a.second - (c.second - a.second) / 2)
                    else Mat((b.first - a.first) * 2, (c.first - a.first) * 2, a.first * 3 - b.first - c.first, (b.second - a.second) * 2, (c.second - a.second) * 2, a.second * 3 - b.second - c.second)
                back.inverse()?.let { m["transform"] = made("m00" to it.a.toFloat(), "m01" to it.c.toFloat(), "m02" to it.e.toFloat(), "m10" to it.b.toFloat(), "m11" to it.d.toFloat(), "m12" to it.f.toFloat()) }
            }
        }
        if (type == "IMAGE") {
            p.s("imageRef")?.let { h -> hashes += h; m["image"] = made("hash" to h) }
            m["imageScaleMode"] = p.s("scaleMode"); m["transform"] = matrix(p["imageTransform"]); m["scale"] = p.f("scalingFactor"); m["rotation"] = p.f("rotation")
            p["filters"].obj()?.let { f -> m["paintFilter"] = made("exposure" to f.f("exposure"), "contrast" to f.f("contrast")?.let { it * 0.3f }, "vibrance" to f.f("saturation"), "temperature" to f.f("temperature"), "tint" to f.f("tint"), "highlights" to f.f("highlights"), "shadows" to f.f("shadows")) }
        }
        return Made(m.filterValues { it != null })
    }

    internal fun effect(e: JsonObject): Fields? {
        val type = e.s("type") ?: return null
        return made("type" to (if (type == "LAYER_BLUR") "FOREGROUND_BLUR" else type), "visible" to e.b("visible"), "radius" to e.f("radius"), "spread" to e.f("spread"), "color" to color(e["color"].obj()), "offset" to xy(e["offset"].obj()),
            "showShadowBehindNode" to e.b("showShadowBehindNode"), "blurOpType" to (if (e.s("blurType") == "PROGRESSIVE") "PROGRESSIVE" else null), "startOffset" to xy(e["startOffset"].obj()), "endOffset" to xy(e["endOffset"].obj()), "startRadius" to e.f("startRadius"),
            "noiseSize" to e.f("noiseSize")?.let { made("x" to it, "y" to it) }, "density" to e.f("density"),
            "specularAngle" to e.f("lightAngle"), "specularIntensity" to e.f("lightIntensity"), "refractionIntensity" to e.f("refraction"), "refractionRadius" to e.f("depth"), "chromaticAberration" to e.f("dispersion"), "bevelSize" to e.f("splay"))
    }

    private fun outlines(a: JsonElement?): List<Fields>? = a.arr().mapNotNull { it.obj() }.takeIf { it.isNotEmpty() }?.map { g ->
        blobs += commands(path(g.s("path").orEmpty()))
        made("windingRule" to (if (g.s("windingRule") == "EVENODD") "ODD" else "NONZERO"), "commandsBlob" to blobs.size - 1, "styleID" to 0)
    }

    private fun text(o: JsonObject, m: HashMap<String, Any?>) {
        val st = o["style"].obj() ?: JsonObject(emptyMap())
        look(st, m)
        m["textAutoResize"] = st.s("textAutoResize") ?: "NONE"
        m["textAlignHorizontal"] = st.s("textAlignHorizontal"); m["textAlignVertical"] = st.s("textAlignVertical")
        if (st.s("textTruncation") == "ENDING") { m["textTruncation"] = "ENDING"; m["maxLines"] = st.f("maxLines")?.toInt() }
        val chars = o.s("characters").orEmpty()
        val lines = o["lineTypes"].arr().map { (it as? JsonPrimitive)?.contentOrNull }; val deep = o["lineIndentations"].arr().map { (it as? JsonPrimitive)?.intOrNull ?: 0 }
        m["textData"] = made(
            "characters" to chars, "characterStyleIDs" to o["characterStyleOverrides"].arr().map { (it as? JsonPrimitive)?.intOrNull ?: 0 },
            "styleOverrideTable" to o["styleOverrideTable"].obj()?.entries?.mapNotNull { (k, v) -> val s = v.obj() ?: return@mapNotNull null; val r = HashMap<String, Any?>(); look(JsonObject(st + s), r); r["styleID"] = k.toIntOrNull() ?: return@mapNotNull null
                s["fills"].arr().mapNotNull { it.obj()?.let(::paint) }.takeIf { it.isNotEmpty() }?.let { r["fillPaints"] = it }; Made(r.filterValues { it != null }) },
            "lines" to lines.mapIndexed { i, t -> made("lineType" to when (t) { "ORDERED" -> "ORDERED_LIST"; "UNORDERED" -> "UNORDERED_LIST"; else -> "PLAIN" }, "indentationLevel" to deep.getOrElse(i) { 0 }, "isFirstLineOfList" to (i == 0 || lines[i - 1] != t)) },
        )
        // How many lines there are isn't said: it follows from the height of one
        val lh = st.f("lineHeightPx") ?: 0f; val h = o["size"].obj()?.f("y") ?: o["absoluteBoundingBox"].obj()?.f("height") ?: 0f
        if (lh > 1f && h > 0f && st.f("paragraphSpacing") == null) { val rows = (h / lh + 0.35f).toInt().coerceAtLeast(1); if (st.s("textAutoResize") != null && st.s("textAutoResize") != "NONE") m["derivedTextData"] = made("baselines" to List(rows) { made("x" to 0f) }) }
    }

    private fun look(s: JsonObject, m: HashMap<String, Any?>) {
        m["fontSize"] = s.f("fontSize")
        val fam = s.s("fontFamily")
        if (fam != null || s.f("fontWeight") != null || s.b("italic") != null) {
            val w = s.f("fontWeight")?.toInt() ?: 400
            val name = when { w < 150 -> "Thin"; w < 250 -> "ExtraLight"; w < 350 -> "Light"; w < 450 -> "Regular"; w < 550 -> "Medium"; w < 650 -> "SemiBold"; w < 750 -> "Bold"; w < 850 -> "ExtraBold"; else -> "Black" }
            m["fontName"] = made("family" to fam, "style" to if (s.b("italic") == true) "$name Italic" else name)
        }
        m["textCase"] = s.s("textCase"); m["textDecoration"] = s.s("textDecoration"); m["paragraphSpacing"] = s.f("paragraphSpacing")
        s.f("letterSpacing")?.let { m["letterSpacing"] = made("value" to it, "units" to "PIXELS") }
        s.f("lineHeightPx")?.let { m["lineHeight"] = made("value" to it, "units" to "PIXELS") }
    }

    private fun interaction(i: JsonObject): Fields? {
        val t = i["trigger"].obj() ?: return null
        val event = when (t.s("type")) { "ON_CLICK" -> "ON_CLICK"; "ON_HOVER" -> "ON_HOVER"; "ON_PRESS" -> "ON_PRESS"; "ON_DRAG" -> "DRAG"; "AFTER_TIMEOUT" -> "AFTER_TIMEOUT"; "MOUSE_ENTER" -> "MOUSE_ENTER"; "MOUSE_LEAVE" -> "MOUSE_LEAVE"; "MOUSE_UP" -> "MOUSE_UP"; "MOUSE_DOWN" -> "MOUSE_DOWN"; "ON_MEDIA_END" -> "ON_MEDIA_END"; else -> return null }
        val actions = i["actions"].arr().mapNotNull { it.obj() }.mapNotNull { a ->
            val tr = a["transition"].obj()
            val dir = tr?.s("direction") // the way the new screen goes
            val from = when (dir) { "LEFT" -> "RIGHT"; "RIGHT" -> "LEFT"; "TOP" -> "BOTTOM"; "BOTTOM" -> "TOP"; else -> "RIGHT" }
            val move = when (tr?.s("type")) { null -> "INSTANT_TRANSITION"; "DISSOLVE" -> "DISSOLVE"; "SMART_ANIMATE" -> "SMART_ANIMATE"; "SCROLL_ANIMATE" -> "SCROLL_ANIMATE"; "MOVE_IN" -> "MOVE_FROM_$from"; "MOVE_OUT" -> "MOVE_OUT_TO_$dir"; "PUSH" -> "PUSH_FROM_$from"; "SLIDE_IN" -> "SLIDE_FROM_$from"; "SLIDE_OUT" -> "SLIDE_OUT_TO_$dir"; else -> "DISSOLVE" }
            val e = tr?.get("easing").obj()
            val ease = when (e?.s("type")) { "EASE_IN" -> "IN_CUBIC"; "EASE_IN_AND_OUT" -> "INOUT_CUBIC"; "LINEAR" -> "LINEAR"; "EASE_IN_BACK" -> "IN_BACK_CUBIC"; "EASE_OUT_BACK" -> "OUT_BACK_CUBIC"; "EASE_IN_AND_OUT_BACK" -> "INOUT_BACK_CUBIC"; "CUSTOM_CUBIC_BEZIER" -> "CUSTOM_CUBIC"
                "GENTLE" -> "GENTLE_SPRING"; "QUICK" -> "SPRING_PRESET_ONE"; "BOUNCY" -> "SPRING_PRESET_TWO"; "SLOW" -> "SPRING_PRESET_THREE"; "CUSTOM_SPRING" -> "CUSTOM_SPRING"; else -> "OUT_CUBIC" }
            val curve = e?.get("easingFunctionCubicBezier").obj()?.let { listOf(it.f("x1"), it.f("y1"), it.f("x2"), it.f("y2")) } ?: e?.get("easingFunctionSpring").obj()?.let { listOf(it.f("mass"), it.f("stiffness"), it.f("damping")) }
            val base = arrayOf<Pair<String, Any?>>("transitionType" to move, "transitionDuration" to tr?.f("duration"), "easingType" to ease, "easingFunction" to curve, "transitionShouldSmartAnimate" to tr?.b("matchLayers"))
            when (a.s("type")) {
                "BACK" -> made("connectionType" to "BACK", *base); "CLOSE" -> made("connectionType" to "CLOSE", *base); "URL" -> made("connectionType" to "URL", "connectionURL" to a.s("url"))
                "NODE" -> a.s("destinationId")?.let { d -> made("connectionType" to "INTERNAL_NODE", "navigationType" to when (a.s("navigation")) { "OVERLAY" -> "OVERLAY"; "SWAP" -> "SWAP"; "CHANGE_TO" -> "SWAP_STATE"; "SCROLL_TO" -> "SCROLL_TO"; else -> "NAVIGATE" }, "transitionNodeID" to guid(d), *base) }
                else -> null
            }
        }
        // (web: seconds; milliseconds in some answers of long ago)
        val wait = t.f("timeout") ?: t.f("delay")
        return if (actions.isEmpty()) null else made("event" to made("interactionType" to event, "transitionTimeout" to wait), "actions" to actions)
    }

    private fun commands(segs: List<Seg>): ByteArray {
        val o = Out(segs.size * 25 + 16)
        for (s in segs) { o.byte(when (s.k) { 0 -> 1; 1 -> 2; 2 -> 3; 3 -> 4; else -> 0 }); s.p.forEach { o.u32(it.toRawBits()) } }
        return o.done()
    }

    /** An outline as the web writes it: only M, L, H, V, C, Q and Z, all in whole places. */
    internal fun path(d: String): List<Seg> {
        val out = ArrayList<Seg>(); var i = 0; var x = 0f; var y = 0f; var cmd = ' '; var sx = 0f; var sy = 0f
        fun skip() { while (i < d.length && (d[i] == ' ' || d[i] == ',' || d[i] == '\n')) i++ }
        fun num(): Float { skip(); val s = i; if (i < d.length && (d[i] == '-' || d[i] == '+')) i++; while (i < d.length && (d[i].isDigit() || d[i] == '.' || d[i] == 'e' || d[i] == 'E' || (d[i] == '-' || d[i] == '+') && (d[i - 1] == 'e' || d[i - 1] == 'E'))) i++; return d.substring(s, i).toFloatOrNull() ?: 0f }
        while (true) {
            skip(); if (i >= d.length) break
            if (d[i].isLetter()) cmd = d[i++] else if (cmd == 'Z' || cmd == 'z' || cmd == ' ') break
            when (cmd) {
                'M' -> { x = num(); y = num(); sx = x; sy = y; out += Seg(0, listOf(x, y)); cmd = 'L' }
                'L' -> { x = num(); y = num(); out += Seg(1, listOf(x, y)) }
                'H' -> { x = num(); out += Seg(1, listOf(x, y)) }
                'V' -> { y = num(); out += Seg(1, listOf(x, y)) }
                'C' -> { val p = List(6) { num() }; x = p[4]; y = p[5]; out += Seg(3, p) }
                'Q' -> { val p = List(4) { num() }; x = p[2]; y = p[3]; out += Seg(2, p) }
                'Z', 'z' -> { out += Seg(4); x = sx; y = sy }
                else -> return out
            }
        }
        return out
    }
}
