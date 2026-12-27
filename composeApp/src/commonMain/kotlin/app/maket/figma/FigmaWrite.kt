// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

import app.maket.editor.ONE_FONT
import app.maket.editor.handles
import app.maket.editor.outline
import app.maket.editor.toSegs
import app.maket.editor.variantProps
import app.maket.model.AutoLayout
import app.maket.model.CompPropType
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.FontKind
import app.maket.model.ImageAdjust
import app.maket.model.ImageScale
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.ProtoDir
import app.maket.model.ProtoEasing
import app.maket.model.ProtoTrigger
import app.maket.model.Pt
import app.maket.model.Reaction
import app.maket.model.withOwnIds
import app.maket.model.Seg
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.TextSpan
import app.maket.model.allEffects
import app.maket.model.allInteractions
import app.maket.model.canonical
import app.maket.model.center
import app.maket.model.has3d
import kotlin.io.encoding.Base64
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

private typealias Rec = LinkedHashMap<String, Any?>

/**
 * Writes a design as Figma does: as a `.fig` file, or as what lies on the clipboard after copying in it. [picture] draws a layer
 * that Figma has nothing like (3D) into a PNG.
 */
class FigmaWrite(design: Document, private val picture: ((Node, List<Node>) -> ByteArray?)? = null) {
    private val doc = design.withOwnIds()
    // The layers are put into Figma's form one by one as they are met: a design of any size takes little more room than its file
    private val records = Out(1 shl 16)
    private var recordCount = 0
    private fun emit(r: Rec) { FigmaSchema.kiwi.add(records, "NodeChange", r); recordCount++ }
    private val blobs = ArrayList<ByteArray>()
    /** Layers are only being compared: their outlines aren't needed. */
    private var dry = 0

    /** A picture that goes along: one of the design's (read again when its turn comes to be written), or bytes made here. */
    private class Pic(val id: String?, val bytes: ByteArray?)
    private class Known(val hash: ByteArray, val w: Int, val h: Int)
    private val images = LinkedHashMap<String, Pic>()
    private val known = HashMap<String, Known?>()
    private val pasted = HashMap<String, Int>()
    private var next = 10
    private val ids = HashMap<String, Int>()
    private val varIds = HashMap<String, Int>()

    private fun guid(n: Int) = mapOf("sessionID" to 1, "localID" to n)
    private fun guidOf(id: String) = guid(ids.getOrPut(id) { next++ })
    private val document = mapOf("sessionID" to 0, "localID" to 0)
    private val hidden = mapOf("sessionID" to 0, "localID" to 2)

    /** Places among brothers: words that sort one after another. */
    private fun place(i: Int): String { var v = i + 1; val c = CharArray(4); for (k in 3 downTo 0) { c[k] = (35 + v % 90).toChar(); v /= 90 }; return c.concatToString() }

    // ------------------------------------------------------------------ the two forms

    /** The whole design as a `.fig` file. */
    fun file(cover: ByteArray?): ByteArray = ByteStore().also { file(it, cover) }.done()

    /** The same, written into [to] piece by piece. [cover] is the picture Figma shows for the file: it doesn't take a file without one. */
    fun file(to: ByteSink, cover: ByteArray?, area: androidx.compose.ui.geometry.Rect? = null, alive: () -> Unit = {}) {
        emit(rec("guid" to document, "phase" to "CREATED", "type" to "DOCUMENT", "name" to "Document", "visible" to true, "opacity" to 1f, "transform" to matrix(Mat.One), "strokeWeight" to 0f, "strokeAlign" to "CENTER", "strokeJoin" to "BEVEL", "documentColorProfile" to "SRGB"))
        for (p in doc.pages) for (n in p.nodes) { byId[n.id] = n; if (n.isComponent) mains += n.id }
        for (p in doc.pages) pageOf[p.id] = p.nodes.groupBy { it.parentId }
        doc.pages.forEachIndexed { i, p ->
            val id = guidOf(p.id)
            val bg = p.background.takeIf { it != 0L } ?: 0xFFF5F5F5L
            emit(rec("guid" to id, "phase" to "CREATED", "parentIndex" to mapOf("guid" to document, "position" to place(i)), "type" to "CANVAS", "name" to p.name, "visible" to true, "opacity" to 1f, "transform" to matrix(Mat.One),
                "strokeWeight" to 0f, "strokeAlign" to "CENTER", "strokeJoin" to "BEVEL", "backgroundColor" to color(bg), "backgroundOpacity" to 1f, "backgroundEnabled" to true))
        }
        emit(rec("guid" to hidden, "phase" to "CREATED", "parentIndex" to mapOf("guid" to document, "position" to "~"), "type" to "CANVAS", "name" to "Internal Only Canvas", "visible" to false, "opacity" to 1f,
            "transform" to matrix(Mat.One), "strokeWeight" to 0f, "strokeAlign" to "CENTER", "strokeJoin" to "BEVEL", "internalOnly" to true))
        variables(); styles()
        for (p in doc.pages) {
            alive()
            val id = guidOf(p.id)
            flows = p.flows.withIndex().associate { (k, f) -> f.frameId to mapOf("name" to f.name, "description" to f.description, "position" to place(k)) }
            tree = pageOf.getValue(p.id)
            tree[null].orEmpty().forEachIndexed { k, n -> alive(); layer(n, id, k, Mat.One) }
        }
        val head = cover?.let(PictureHead::of)?.takeIf { it.kind == "png" && it.w > 0 && it.h > 0 }
        val face = if (head != null) cover else plainPng(400, 300, 0xE6E0E9)
        val w = head?.w ?: 400; val h = head?.h ?: 300
        fun whole(v: Float) = kotlin.math.round(v).let { if (it.isFinite()) it.toInt() else 0 }
        val meta = "{\"client_meta\":{\"background_color\":{\"r\":0.9607843160629272,\"g\":0.9607843160629272,\"b\":0.9607843160629272,\"a\":1},\"thumbnail_size\":{\"width\":$w,\"height\":$h}," +
            "\"render_coordinates\":{\"x\":${whole(area?.left ?: 0f)},\"y\":${whole(area?.top ?: 0f)},\"width\":${area?.width?.let(::whole) ?: w},\"height\":${area?.height?.let(::whole) ?: h}}},\"file_name\":${json(doc.name)},\"developer_related_links\":[]}"
        val zip = ZipWriter(to)
        zip.put("canvas.fig", canvas(rec()))
        zip.put("thumbnail.png", face)
        zip.put("meta.json", meta.encodeToByteArray())
        zip.put("images/", ByteArray(0))
        for ((hash, p) in images) { alive(); (p.bytes ?: p.id?.let(::read))?.let { zip.put("images/$hash", it) } }
        zip.end()
    }

    /** The layers [roots] of a page, as the web page Figma takes from the clipboard. */
    fun clipboard(roots: List<Node>, page: List<Node>): String {
        emit(rec("guid" to document, "phase" to "CREATED", "type" to "DOCUMENT", "name" to "Document", "visible" to true, "opacity" to 1f, "transform" to matrix(Mat.One), "documentColorProfile" to "SRGB"))
        val canvas = mapOf("sessionID" to 0, "localID" to 1)
        emit(rec("guid" to canvas, "phase" to "CREATED", "parentIndex" to mapOf("guid" to document, "position" to "!"), "type" to "CANVAS", "name" to "Page 1", "visible" to true, "opacity" to 1f, "transform" to matrix(Mat.One), "backgroundOpacity" to 1f))
        loose = true
        tree = page.groupBy { it.parentId }
        fun walk(n: Node) { byId[n.id] = n; if (n.isComponent) mains += n.id; tree[n.id]?.forEach(::walk) }
        roots.forEach(::walk)
        roots.forEachIndexed { k, n -> layer(n, canvas, k, Mat.One) }
        val paste = (abs(doc.id.hashCode().toLong() * 31 + next * 7919L + app.maket.platform.nowMillis()) % 1_000_000_000L).toInt()
        val bytes = canvas(rec("pasteID" to paste, "pasteFileKey" to "noderaft", "pasteAssetType" to "UNKNOWN"))
        val meta = Base64.Default.encode("{\"fileKey\":\"noderaft\",\"pasteID\":$paste,\"dataType\":\"scene\"}".encodeToByteArray())
        return "<meta charset='utf-8'><span data-metadata=\"<!--(figmeta)$meta(/figmeta)-->\"></span><span data-buffer=\"<!--(figma)${Base64.Default.encode(bytes)}(/figma)-->\"></span>"
    }

    /** Layers go through the clipboard: nothing can be looked up in a file beside them, so their pictures lie among them. */
    private var loose = false

    private fun canvas(more: Rec): ByteArray {
        val kiwi = FigmaSchema.kiwi
        val all = Out(records.size + blobs.sumOf { it.size + 8 } + 256)
        kiwi.add(all, "Message", rec("type" to "NODE_CHANGES", "sessionID" to 0, "ackID" to 0).apply { putAll(more) }); all.back(1)
        kiwi.list(all, "Message", "nodeChanges", recordCount); all.bytes(records.data, 0, records.size)
        records.empty()
        if (blobs.isNotEmpty()) { kiwi.list(all, "Message", "blobs", blobs.size); for (b in blobs) kiwi.add(all, "Blob", mapOf("bytes" to b)); blobs.clear() }
        all.byte(0)
        val data = app.maket.platform.deflateBytes(all.done())
        val o = Out(data.size + FigmaSchema.packed.size + 32)
        o.bytes("fig-kiwi".encodeToByteArray()); o.u32(101)
        o.u32(FigmaSchema.packed.size); o.bytes(FigmaSchema.packed)
        o.u32(data.size); o.bytes(data)
        return o.done()
    }

    private fun rec(vararg p: Pair<String, Any?>): Rec = LinkedHashMap<String, Any?>().apply { for ((k, v) in p) if (v != null) put(k, v) }
    private fun json(s: String) = buildString { append('"'); for (c in s) when { c == '"' || c == '\\' -> append('\\').append(c); c < ' ' -> append(' '); else -> append(c) }; append('"') }

    // ------------------------------------------------------------------ layers

    private val byId = HashMap<String, Node>()
    private val mains = HashSet<String>()
    private val pageOf = HashMap<String, Map<String?, List<Node>>>()
    private var tree: Map<String?, List<Node>> = emptyMap()
    private var flows: Map<String, Any?> = emptyMap()

    private fun matrix(m: Mat) = mapOf("m00" to m.a.toFloat(), "m01" to m.c.toFloat(), "m02" to m.e.toFloat(), "m10" to m.b.toFloat(), "m11" to m.d.toFloat(), "m12" to m.f.toFloat())

    private fun layer(n: Node, parent: Any, at: Int, around: Mat) {
        val instance = if (isInstance(n, tree)) instance(n, n.mainId!!, around) else null
        val r = instance ?: fields(n, around)
        emit(rec("guid" to guidOf(n.id), "phase" to "CREATED", "parentIndex" to mapOf("guid" to parent, "position" to place(at))).apply { putAll(r) })
        if (instance != null || flat(n)) return
        val m = n.world(); val g = guidOf(n.id)
        tree[n.id].orEmpty().forEachIndexed { k, c -> layer(c, g, k, m) }
    }

    /** Drawn into one picture: its insides don't go along as layers. */
    private fun flat(n: Node) = n.has3d() && picture != null

    /** Everything a layer's record says of it, but for its number and place in the tree. */
    private fun fields(n: Node, around: Mat): Rec {
        val m = (around.inverse() ?: Mat.One) * n.world()
        val r = rec("name" to n.name, "visible" to n.visible, "opacity" to n.opacity.coerceIn(0f, 1f), "transform" to matrix(m), "size" to mapOf("x" to n.w, "y" to n.h), "strokeJoin" to "MITER", "strokeAlign" to "INSIDE", "strokeWeight" to 1f)
        if (n.locked) r["locked"] = true
        if (n.blend != app.maket.model.LayerBlend.NORMAL) r["blendMode"] = n.blend.name
        if (n.isMask) { r["mask"] = true; r["maskType"] = "ALPHA" }
        if (n.lockAspect) r["proportionsConstrained"] = true
        side(n.constraintH)?.let { r["horizontalConstraint"] = it }; side(n.constraintV)?.let { r["verticalConstraint"] = it }
        if (flat(n)) picture?.invoke(n, tree.values.flatten())?.let { png ->
            // (3D has no form in Figma: its picture stands there, with what sticks out of the box)
            val b = app.maket.editor.exportBounds(listOf(n), tree.values.flatten())
            r["type"] = "ROUNDED_RECTANGLE"
            if (b != null) { r["size"] = mapOf("x" to b.width, "y" to b.height); r["transform"] = matrix((around.inverse() ?: Mat.One) * Mat(1.0, 0.0, b.left.toDouble(), 0.0, 1.0, b.top.toDouble())) }
            r["opacity"] = 1f
            r["fillPaints"] = listOf(rec("type" to "IMAGE", "opacity" to 1f, "visible" to true, "blendMode" to "NORMAL", "image" to image(png, n.name), "originalImageWidth" to PictureHead.of(png).w, "originalImageHeight" to PictureHead.of(png).h, "imageScaleMode" to "STRETCH"))
            return r
        }
        strokes(n, r); corners(n, r); inLayout(n, r)
        if (n.type != NodeType.IMAGE && n.type != NodeType.LINE) n.fills.mapNotNull { paint(it, n) }.takeIf { it.isNotEmpty() }?.let { r["fillPaints"] = it }
        n.allEffects().mapNotNull(::effect).takeIf { it.isNotEmpty() }?.let { r["effects"] = it }
        interactions(n).takeIf { it.isNotEmpty() }?.let { r["prototypeInteractions"] = it }
        flows[n.id]?.let { r["prototypeStartingPoint"] = it }
        if (n.scrollFixed) r["scrollBehavior"] = "FIXED_WHEN_CHILD_OF_SCROLLING_FRAME" else if (n.scrollSticky) r["scrollBehavior"] = "STICKY_SCROLLS"
        bindings(n, r)
        when (n.type) {
            NodeType.GROUP -> { r["type"] = "FRAME"; r["resizeToFit"] = true; r["frameMaskDisabled"] = false; r.remove("strokePaints"); r.remove("fillPaints") }
            NodeType.FRAME -> frame(n, r)
            NodeType.RECT -> r["type"] = "ROUNDED_RECTANGLE"
            NodeType.IMAGE -> { r["type"] = "ROUNDED_RECTANGLE"; r["fillPaints"] = listOf(photo(n)) }
            NodeType.ELLIPSE -> {
                r["type"] = "ELLIPSE"
                if (n.arcSweep < 359.99f || n.arcRatio > 0f) r["arcData"] = mapOf("startingAngle" to n.arcStart * RAD, "endingAngle" to (n.arcStart + n.arcSweep) * RAD, "innerRadius" to n.arcRatio)
            }
            NodeType.POLYGON -> { r["type"] = "REGULAR_POLYGON"; r["count"] = n.sides.coerceAtLeast(3) }
            NodeType.STAR -> { r["type"] = "STAR"; r["count"] = n.sides.coerceAtLeast(3); r["starInnerScale"] = n.innerRatio }
            NodeType.LINE -> if (n.straight()) { r["type"] = "LINE"; r["strokeAlign"] = "CENTER"; r["size"] = mapOf("x" to hypot(n.points[1].x - n.points[0].x, n.points[1].y - n.points[0].y), "y" to 0f) } else vector(n, r)
            NodeType.PATH -> vector(n, r)
            NodeType.TEXT -> text(n, r)
        }
        return r
    }

    private fun side(c: Int) = when (c) { 1 -> "MAX"; 2 -> "STRETCH"; 3 -> "CENTER"; 4 -> "SCALE"; else -> null }

    private fun frame(n: Node, r: Rec) {
        r["type"] = if (n.isComponent) "SYMBOL" else "FRAME"
        r["frameMaskDisabled"] = !n.clip
        when (n.overflow) { 1 -> r["scrollDirection"] = "VERTICAL"; 2 -> r["scrollDirection"] = "HORIZONTAL"; 3 -> r["scrollDirection"] = "BOTH" }
        n.overlay?.let { o ->
            r["overlayPositionType"] = o.position.name
            r["overlayBackgroundInteraction"] = if (o.closeOutside) "CLOSE_ON_CLICK_OUTSIDE" else "NONE"
            if (o.background != 0L) r["overlayBackgroundAppearance"] = mapOf("backgroundType" to "SOLID_COLOR", "backgroundColor" to color(o.background))
        }
        if (n.isComponent) r["isSymbolPublishable"] = true
        if (n.isComponentSet) { r["isStateGroup"] = true; r["isPublishable"] = true }
        // The set's kinds of variant, and each variant's own ones
        if (n.isComponentSet) {
            val all = LinkedHashMap<String, LinkedHashSet<String>>()
            tree[n.id].orEmpty().filter { it.isComponent }.forEach { v -> variantProps(v.name).forEach { (k, x) -> all.getOrPut(k) { LinkedHashSet() } += x } }
            r["stateGroupPropertyValueOrders"] = all.map { (k, v) -> mapOf("property" to k, "values" to v.toList()) }
            r["componentPropDefs"] = defs(n, 0) + all.entries.mapIndexed { i, (k, v) -> mapOf("id" to guidOf("variant:${n.id}:$k"), "name" to k, "initialValue" to emptyMap<String, Any?>(), "sortPosition" to place(500 + i), "type" to "VARIANT", "preferredValues" to mapOf("stringValues" to v.toList())) }
        } else if (n.isComponent) {
            val set = n.parentId?.let { byId[it] }?.takeIf { it.isComponentSet }
            if (set == null) defs(n, 0).takeIf { it.isNotEmpty() }?.let { r["componentPropDefs"] = it }
            else r["variantPropSpecs"] = variantProps(n.name).map { (k, v) -> mapOf("propDefId" to guidOf("variant:${set.id}:$k"), "value" to v) }
        }
        if (n.varMode != null && doc.varModes.any { it.id == n.varMode }) r["variableModeBySetMap"] = mapOf("entries" to listOf(mapOf("variableSetID" to mapOf("guid" to guidOf("colours")), "variableModeID" to guidOf("mode:${n.varMode}"))))
        val l = n.layout?.takeIf { it.direction != LayoutDirection.NONE } ?: return
        val row = l.direction == LayoutDirection.HORIZONTAL
        val pl = n.parentId?.let { byId[it] }?.layout?.takeIf { it.direction != LayoutDirection.NONE && !n.absolute }
        val hugW = l.hugsW && !(n.fillW && pl?.hugsW == false); val hugH = l.hugsH && !(n.fillH && pl?.hugsH == false)
        fun size(hug: Boolean) = if (hug) "RESIZE_TO_FIT_WITH_IMPLICIT_SIZE" else "FIXED"
        fun align(a: LayoutAlign) = when (a) { LayoutAlign.START -> "MIN"; LayoutAlign.CENTER -> "CENTER"; LayoutAlign.END -> "MAX" }
        r["stackMode"] = l.direction.name; r["stackSpacing"] = l.gap
        r["stackHorizontalPadding"] = l.paddingH; r["stackVerticalPadding"] = l.paddingV; r["stackPaddingRight"] = l.padX - l.paddingH; r["stackPaddingBottom"] = l.padY - l.paddingV
        r["stackPrimarySizing"] = size(if (row) hugW else hugH); r["stackCounterSizing"] = size(if (row) hugH else hugW)
        r["stackPrimaryAlignItems"] = if (l.spaceBetween) "SPACE_BETWEEN" else align(l.justify); r["stackCounterAlignItems"] = align(l.align)
        if (l.wrap && row) { r["stackWrap"] = "WRAP"; r["stackCounterSpacing"] = l.crossGap ?: Float.NaN }
        r["bordersTakeSpace"] = false
    }

    /** What the frame around lays down for the layer. */
    private fun inLayout(n: Node, r: Rec) {
        n.limits?.let { l ->
            if (l.minW != null || l.minH != null) r["minSize"] = mapOf("value" to mapOf("x" to (l.minW ?: 0f), "y" to (l.minH ?: 0f)))
            if (l.maxW != null || l.maxH != null) r["maxSize"] = mapOf("value" to mapOf("x" to (l.maxW ?: Float.POSITIVE_INFINITY), "y" to (l.maxH ?: Float.POSITIVE_INFINITY)))
        }
        val pl = n.parentId?.let { byId[it] }?.layout?.takeIf { it.direction != LayoutDirection.NONE } ?: return
        if (n.absolute) { r["stackPositioning"] = "ABSOLUTE"; return }
        val row = pl.direction == LayoutDirection.HORIZONTAL
        if (if (row) n.fillW else n.fillH) r["stackChildPrimaryGrow"] = 1f
        if (if (row) n.fillH else n.fillW) r["stackChildAlignSelf"] = "STRETCH"
    }

    private fun corners(n: Node, r: Rec) {
        val rs = n.cornerRadii
        if (n.type == NodeType.GROUP || n.type == NodeType.ELLIPSE || n.type == NodeType.LINE || n.type == NodeType.TEXT) return
        val boxy = n.type == NodeType.FRAME || n.type == NodeType.RECT || n.type == NodeType.IMAGE
        val c = List(4) { i -> rs.getOrNull(i)?.takeIf { it >= 0f } ?: n.cornerRadius }
        if (c.all { it == 0f }) return
        r["cornerRadius"] = if (c.all { it == c[0] }) c[0] else n.cornerRadius.coerceAtLeast(0f)
        if (boxy) {
            r["rectangleTopLeftCornerRadius"] = c[0]; r["rectangleTopRightCornerRadius"] = c[1]; r["rectangleBottomRightCornerRadius"] = c[2]; r["rectangleBottomLeftCornerRadius"] = c[3]
            r["rectangleCornerRadiiIndependent"] = c.any { it != c[0] }
        }
        if (n.cornerSmoothing > 0f) r["cornerSmoothing"] = n.cornerSmoothing
    }

    // ------------------------------------------------------------------ paints

    private fun color(c: Long) = mapOf("r" to ((c shr 16) and 0xFF) / 255f, "g" to ((c shr 8) and 0xFF) / 255f, "b" to (c and 0xFF) / 255f, "a" to ((c shr 24) and 0xFF) / 255f)

    /** A colour goes solid with its transparency beside it, as Figma keeps it. */
    private fun solid(c: Long, varId: String?, on: Boolean): Rec = rec("type" to "SOLID", "color" to color(c or 0xFF000000L), "opacity" to ((c shr 24) and 0xFF) / 255f, "visible" to on, "blendMode" to "NORMAL").apply {
        varIds[varId ?: return@apply]?.let { put("colorVar", mapOf("value" to mapOf("alias" to mapOf("guid" to guid(it))), "dataType" to "ALIAS", "resolvedDataType" to "COLOR")) }
    }

    internal fun paint(f: Fill, n: Node): Rec? = when (f.type) {
        FillType.SOLID -> solid(f.color, f.varId, f.visible)
        FillType.IMAGE -> f.imageId?.let(::pictureOf)?.let { b ->
            rec("type" to "IMAGE", "opacity" to f.opacity, "visible" to f.visible, "blendMode" to "NORMAL", "image" to image(b, n.name), "originalImageWidth" to b.w, "originalImageHeight" to b.h, "rotation" to f.turn * 90f, "scale" to f.tile,
                "imageScaleMode" to when (f.imageMode) { 1 -> "FIT"; 2 -> "STRETCH"; 3 -> "TILE"; else -> "FILL" },
                "transform" to matrix(f.place.takeIf { it.size == 6 }?.map { it.toDouble() }?.let { Mat(it[0], it[1], it[2], it[3], it[4], it[5]).inverse() } ?: Mat.One), "paintFilter" to filter(f.adjust)).apply { if (f.place.size == 6) put("imageScaleMode", "STRETCH") }
        }
        else -> gradient(f, n)
    }

    private fun gradient(f: Fill, n: Node): Rec {
        val type = when (f.type) { FillType.RADIAL -> "GRADIENT_RADIAL"; FillType.ANGULAR -> "GRADIENT_ANGULAR"; FillType.STAR -> if (f.points == 4) "GRADIENT_DIAMOND" else "GRADIENT_RADIAL"; else -> "GRADIENT_LINEAR" }
        // The handles in shares of the layer
        val (a, b) = f.handles(n.copy(x = 0f, y = 0f)).let { (p, q) -> Pt(p.x / n.w.coerceAtLeast(0.01f), p.y / n.h.coerceAtLeast(0.01f)) to Pt(q.x / n.w.coerceAtLeast(0.01f), q.y / n.h.coerceAtLeast(0.01f)) }
        // From the gradient's own square to the layer's: the line from [a] to [b] is its middle row. Across it goes at a right angle, as it is seen
        val w = n.w.coerceAtLeast(0.01f).toDouble(); val h = n.h.coerceAtLeast(0.01f).toDouble()
        val ux = (b.x - a.x).toDouble(); val uy = (b.y - a.y).toDouble()
        val k = if (type == "GRADIENT_LINEAR") 1.0 else f.across.toDouble()
        val px = -uy * h / w * k; val py = ux * w / h * k
        val m = if (type == "GRADIENT_LINEAR") Mat(ux, px, a.x - px / 2, uy, py, a.y - py / 2) else Mat(ux * 2, px * 2, a.x - ux - px, uy * 2, py * 2, a.y - uy - py)
        return rec("type" to type, "opacity" to f.opacity, "visible" to f.visible, "blendMode" to "NORMAL", "stops" to f.stops.ifEmpty { listOf(app.maket.model.GradientStop(0f, f.color), app.maket.model.GradientStop(1f, f.color and 0x00FFFFFFL)) }.map { mapOf("color" to color(it.color), "position" to it.pos) }, "transform" to matrix(m.inverse() ?: Mat.One))
    }

    private fun strokes(n: Node, r: Rec) {
        val s = n.strokes.filter { it.width > 0f }
        val first: StrokeStyle = s.firstOrNull { it.visible } ?: s.firstOrNull() ?: return
        val same = s.filter { it.width == first.width }
        r["strokePaints"] = same.mapNotNull { k -> k.paint?.takeIf { it.type != FillType.SOLID }?.let { paint(it.copy(visible = k.visible && it.visible), n) } ?: solid(k.color, k.varId, k.visible) }
        r["strokeWeight"] = first.width
        r["strokeAlign"] = when (first.align) { 1 -> "INSIDE"; 2 -> "OUTSIDE"; else -> "CENTER" }
        r["strokeJoin"] = when (if (first.join >= 0) first.join else if (first.round) 1 else 0) { 1 -> "ROUND"; 2 -> "BEVEL"; else -> "MITER" }
        when (if (first.cap >= 0) first.cap else if (first.round) 1 else 0) { 1 -> r["strokeCap"] = "ROUND"; 2 -> r["strokeCap"] = "SQUARE" }
        if (first.sides.size == 4) { r["borderStrokeWeightsIndependent"] = true; r["borderTopWeight"] = first.sides[0]; r["borderRightWeight"] = first.sides[1]; r["borderBottomWeight"] = first.sides[2]; r["borderLeftWeight"] = first.sides[3] }
        if (first.dash > 0f) r["dashPattern"] = listOf(first.dash, first.gap)
    }

    /** A picture of the design, the way Figma takes them: PNG, JPEG or GIF, no more than 4096 px a side. Others are drawn anew. */
    private fun read(id: String): ByteArray? {
        val raw = doc.images[id]?.let { runCatching { Base64.Default.decode(it) }.getOrNull() } ?: return null
        val h = PictureHead.of(raw)
        if (h.kind.isNotEmpty() && max(h.w, h.h) <= MOST) return raw
        val all = app.maket.platform.decodeImage(raw) ?: return raw.takeIf { h.kind.isNotEmpty() }
        val k = minOf(1f, MOST.toFloat() / max(all.width, all.height))
        val fit = if (k == 1f) all else androidx.compose.ui.graphics.ImageBitmap((all.width * k).toInt().coerceAtLeast(1), (all.height * k).toInt().coerceAtLeast(1)).also { to ->
            androidx.compose.ui.graphics.Canvas(to).drawImageRect(all, androidx.compose.ui.unit.IntOffset.Zero, androidx.compose.ui.unit.IntSize(all.width, all.height), androidx.compose.ui.unit.IntOffset.Zero,
                androidx.compose.ui.unit.IntSize(to.width, to.height), androidx.compose.ui.graphics.Paint().apply { filterQuality = androidx.compose.ui.graphics.FilterQuality.High })
        }
        return if (h.kind == "jpeg") app.maket.platform.encodeJpeg(fit, 92) else app.maket.platform.encodePng(fit)
    }

    private fun pictureOf(id: String): Known? = known.getOrPut(id) {
        val b = read(id) ?: return@getOrPut null
        val h = PictureHead.of(b); val hash = sha1(b)
        keep(hash, Pic(id, null), b)
        Known(hash, h.w, h.h)
    }

    private fun keep(hash: ByteArray, p: Pic, b: ByteArray) { val name = hash.hex(); if (loose) pasted.getOrPut(name) { blobs += b; blobs.size - 1 } else images.getOrPut(name) { p } }
    private fun image(k: Known, name: String): Rec = rec("hash" to k.hash, "name" to name, "dataBlob" to pasted[k.hash.hex()])
    private fun image(b: ByteArray, name: String): Rec { val h = sha1(b); keep(h, Pic(null, b), b); return image(Known(h, 0, 0), name) }

    private fun filter(a: ImageAdjust?): Map<String, Any?>? = a?.takeIf { !it.isZero }?.let {
        mapOf("tint" to it.tint / 100f, "shadows" to it.shadows / 100f, "highlights" to it.highlights / 100f, "exposure" to it.exposure / 100f, "temperature" to it.temperature / 100f, "vibrance" to it.saturation / 100f, "contrast" to it.contrast / 333f)
    }

    private fun photo(n: Node): Rec {
        val b = n.imageId?.let(::pictureOf) ?: return solid(0xFFE6E0E9L, null, true)
        val crop = n.imageScale == ImageScale.CROP && n.imgW > 0f && n.imgH > 0f && n.w > 0f && n.h > 0f
        val m = if (crop) Mat((n.imgW / n.w).toDouble(), 0.0, (n.imgX / n.w).toDouble(), 0.0, (n.imgH / n.h).toDouble(), (n.imgY / n.h).toDouble()).inverse() ?: Mat.One else Mat.One
        val a = (n.adjust ?: ImageAdjust()).copy(exposure = n.exposure, contrast = n.contrast, saturation = n.saturation, temperature = n.temperature)
        return rec("type" to "IMAGE", "opacity" to n.imageOpacity, "visible" to true, "blendMode" to "NORMAL", "image" to image(b, n.name), "originalImageWidth" to b.w, "originalImageHeight" to b.h, "rotation" to n.imageTurn * 90f, "scale" to n.imageTile, "transform" to matrix(m), "paintFilter" to filter(a),
            "imageScaleMode" to when (n.imageScale) { ImageScale.FILL -> "FILL"; ImageScale.FIT -> "FIT"; ImageScale.TILE -> "TILE"; else -> "STRETCH" })
    }

    internal fun effect(e: Effect): Rec? = when (e.type) {
        EffectType.DROP_SHADOW, EffectType.INNER_SHADOW -> rec("type" to e.type.name, "color" to color(e.color), "offset" to mapOf("x" to e.x, "y" to e.y), "radius" to e.blur, "spread" to e.spread, "visible" to e.visible, "blendMode" to "NORMAL",
            "showShadowBehindNode" to (if (e.type == EffectType.DROP_SHADOW) !e.cut else null))
        EffectType.LAYER_BLUR -> rec("type" to "FOREGROUND_BLUR", "radius" to e.blur, "visible" to e.visible)
        EffectType.BACKGROUND_BLUR -> rec("type" to "BACKGROUND_BLUR", "radius" to e.blur, "visible" to e.visible).apply {
            if (!e.progressive) return@apply
            // The strong blur stands at the side [progDir] looks to
            fun at(p: Float): Map<String, Any?> { val k = p / 100f; return when (e.progDir) { 0 -> mapOf("x" to 0.5f, "y" to k); 1 -> mapOf("x" to 0.5f, "y" to 1f - k); 2 -> mapOf("x" to k, "y" to 0.5f); else -> mapOf("x" to 1f - k, "y" to 0.5f) } }
            put("blurOpType", "PROGRESSIVE"); put("startOffset", at(e.progStart)); put("endOffset", at(e.progEnd)); put("startRadius", 0f)
        }
        EffectType.NOISE -> rec("type" to "NOISE", "color" to color(e.color), "noiseSize" to mapOf("x" to e.size, "y" to e.size), "density" to e.density, "visible" to e.visible, "noiseType" to "MONOTONE", "blendMode" to "NORMAL")
        EffectType.GLASS -> rec("type" to "GLASS", "radius" to e.blur, "visible" to e.visible, "specularAngle" to e.angle, "specularIntensity" to e.light / 100f, "refractionIntensity" to e.refraction / 100f, "refractionRadius" to e.depth,
            "chromaticAberration" to e.dispersion / 100f, "bevelSize" to e.splay / 100f)
        else -> null
    }

    // ------------------------------------------------------------------ outlines

    private class Net {
        val v = ArrayList<FloatArray>(); val style = ArrayList<Int>(); val s = ArrayList<FloatArray>(); val loops = ArrayList<List<Int>>()
        fun point(x: Float, y: Float): Int { v += floatArrayOf(x, y); style += 0; return v.size - 1 }
        fun line(a: Int, ax: Float, ay: Float, b: Int, bx: Float, by: Float): Int { s += floatArrayOf(a.toFloat(), ax, ay, b.toFloat(), bx, by); return s.size - 1 }
        fun bytes(regions: Boolean, evenOdd: Boolean): ByteArray {
            val o = Out(v.size * 12 + s.size * 28 + 64)
            fun f(x: Float) = o.u32(x.toRawBits())
            o.u32(v.size); o.u32(s.size); o.u32(if (regions && loops.isNotEmpty()) 1 else 0)
            v.forEachIndexed { i, p -> o.u32(style[i]); f(p[0]); f(p[1]) }
            for (l in s) { o.u32(0); o.u32(l[0].toInt()); f(l[1]); f(l[2]); o.u32(l[3].toInt()); f(l[4]); f(l[5]) }
            if (regions && loops.isNotEmpty()) { o.u32(if (evenOdd) 0 else 1); o.u32(loops.size); for (l in loops) { o.u32(l.size); l.forEach { o.u32(it) } } }
            return o.done()
        }
    }

    private fun net(points: List<Pt>, closed: Boolean): Net {
        val n = Net()
        points.forEach { n.point(it.x, it.y) }
        val loop = ArrayList<Int>()
        for (i in 0 until points.size - 1) loop += n.line(i, points[i].ox, points[i].oy, i + 1, points[i + 1].ix, points[i + 1].iy)
        if (closed && points.size > 1) { val z = points.size - 1; loop += n.line(z, points[z].ox, points[z].oy, 0, points[0].ix, points[0].iy); n.loops += loop }
        return n
    }

    private fun net(segs: List<Seg>): Net {
        val n = Net()
        var start = -1; var at = -1; var loop = ArrayList<Int>()
        fun end() { if (loop.isNotEmpty() && at == start) n.loops += loop; loop = ArrayList() }
        segs.forEachIndexed { i, s ->
            if (s.k == 0) { end(); start = n.point(s.p[0], s.p[1]); at = start; return@forEachIndexed }
            if (at < 0) { start = n.point(0f, 0f); at = start }
            val (x, y) = n.v[at].let { it[0] to it[1] }
            if (s.k == 4) {
                val o = n.v[start]
                if (at != start) { if (abs(o[0] - x) > 0.001f || abs(o[1] - y) > 0.001f) loop += n.line(at, 0f, 0f, start, 0f, 0f) else { // the last point is the first one
                    val l = n.s.last(); l[3] = start.toFloat(); if (at == n.v.size - 1) { n.v.removeAt(at); n.style.removeAt(at) } }; at = start }
                end(); start = -1; at = -1
                // (what goes on without a new start goes on from there)
                if (i + 1 < segs.size && segs[i + 1].k != 0) { start = n.point(o[0], o[1]); at = start }
                return@forEachIndexed
            }
            val p = s.p; val ex = p[p.size - 2]; val ey = p[p.size - 1]
            val e = n.point(ex, ey)
            loop += when (s.k) {
                2 -> n.line(at, (p[0] - x) * 2 / 3, (p[1] - y) * 2 / 3, e, (p[0] - ex) * 2 / 3, (p[1] - ey) * 2 / 3)
                3 -> n.line(at, p[0] - x, p[1] - y, e, p[2] - ex, p[3] - ey)
                else -> n.line(at, 0f, 0f, e, 0f, 0f)
            }
            at = e
        }
        end()
        return n
    }

    private fun commands(segs: List<Seg>): ByteArray {
        val o = Out(segs.size * 25 + 16)
        for (s in segs) { o.byte(when (s.k) { 0 -> 1; 1 -> 2; 2 -> 3; 3 -> 4; else -> 0 }); s.p.forEach { o.u32(it.toRawBits()) } }
        return o.done()
    }

    private fun blob(b: ByteArray): Int { blobs += b; return blobs.size - 1 }

    private fun vector(n: Node, r: Rec) {
        r["type"] = "VECTOR"
        if (dry > 0) { if (n.segs.isEmpty() || n.cornerRadius > 0f) r.remove("cornerRadius"); return }
        val shape by lazy { n.outline().toSegs(androidx.compose.ui.geometry.Offset(n.x, n.y)) }
        val plain = n.segs.isEmpty() && n.points.isNotEmpty() && !n.smooth && n.points.none { it.r >= 0f }
        val net = if (plain) net(n.points, n.closed && n.type == NodeType.PATH) else net(if (n.segs.isNotEmpty() && n.cornerRadius <= 0f) n.segs else { r.remove("cornerRadius"); shape })
        val table = ArrayList<Any?>()
        if (n.arrowStart || n.arrowEnd) {
            table += mapOf("styleID" to 1, "strokeCap" to "ARROW_LINES")
            if (n.arrowStart && net.v.isNotEmpty()) net.style[0] = 1
            if (n.arrowEnd && net.v.isNotEmpty()) net.style[net.v.size - 1] = 1
        }
        val filled = n.closed || n.type == NodeType.PATH && n.fills.any { it.visible } && net.loops.isNotEmpty()
        r["vectorData"] = rec("vectorNetworkBlob" to blob(net.bytes(filled, n.evenOdd)), "normalizedSize" to mapOf("x" to n.w, "y" to n.h), "styleOverrideTable" to table.takeIf { it.isNotEmpty() })
        r["handleMirroring"] = "NONE"
        if (filled) r["fillGeometry"] = listOf(mapOf("windingRule" to if (n.evenOdd) "ODD" else "NONZERO", "commandsBlob" to blob(commands(if (n.segs.isNotEmpty() && n.cornerRadius <= 0f) n.segs else shape)), "styleID" to 0))
    }

    // ------------------------------------------------------------------ texts

    private fun font(family: String, weight: Int, italic: Boolean) = mapOf("family" to family, "style" to figmaStyle(family, weight, italic), "postscript" to "")

    private fun text(n: Node, r: Rec) {
        r["type"] = "TEXT"
        val fam = figmaFamily(n.fontFamily, n.font)
        r["fontSize"] = n.fontSize; r["fontName"] = font(fam, n.fontWeight, n.italic)
        r["textAlignHorizontal"] = n.textAlign.name; r["textAlignVertical"] = "TOP"
        r["textAutoResize"] = if (n.autoWidth) "WIDTH_AND_HEIGHT" else "HEIGHT"
        r["lineHeight"] = if (n.lineHeight > 0f) mapOf("value" to n.lineHeight, "units" to "PIXELS") else mapOf("value" to 100f, "units" to "PERCENT")
        r["letterSpacing"] = mapOf("value" to n.letterSpacing / n.fontSize.coerceAtLeast(0.1f) * 100f, "units" to "PERCENT")
        when (n.textCase) { 1 -> r["textCase"] = "UPPER"; 2 -> r["textCase"] = "LOWER"; 3 -> r["textCase"] = "TITLE" }
        deco(n.textDecoration)?.let { r["textDecoration"] = it }
        if (n.paragraphGap > 0f) r["paragraphSpacing"] = n.paragraphGap
        if (n.maxLines > 0) { r["textTruncation"] = "ENDING"; r["maxLines"] = n.maxLines }
        r["textUserLayoutVersion"] = 4; r["textExplicitLayoutVersion"] = 1; r["textBidiVersion"] = 1; r["fontVersion"] = ""; r["fontVariations"] = emptyList<Any?>(); r["fontVariantCommonLigatures"] = true; r["fontVariantContextualLigatures"] = true
        r["autoRename"] = n.name == n.text.lineSequence().firstOrNull()?.trim()?.take(48)
        r["textData"] = letters(n, fam)
    }

    private fun deco(d: Int) = if (d and 1 != 0) "UNDERLINE" else if (d and 2 != 0) "STRIKETHROUGH" else null

    private fun letters(n: Node, fam: String): Rec {
        val t = rec("characters" to n.text, "lines" to n.text.split('\n').map { mapOf("lineType" to "PLAIN", "styleId" to 0, "indentationLevel" to 0, "sourceDirectionality" to "AUTO", "listStartOffset" to 0, "isFirstLineOfList" to false) })
        if (n.spans.isEmpty()) return t
        // Spans may lie over each other; Figma has one look for each letter
        val looks = LinkedHashMap<List<TextSpan>, Int>()
        val of = IntArray(n.text.length) { i -> n.spans.filter { i >= it.start && i < it.end }.map { it.copy(start = 0, end = 0) }.let { l -> if (l.isEmpty()) 0 else looks.getOrPut(l) { looks.size + 1 } } }
        t["characterStyleIDs"] = of.toList()
        t["styleOverrideTable"] = looks.map { (l, id) ->
            rec("styleID" to id).apply {
                val size = l.lastOrNull { it.size != null }?.size
                val face = l.lastOrNull { it.family != null || it.font != null }
                size?.let { put("fontSize", it) }
                if (face != null || l.any { it.weight != null || it.italic != null }) put("fontName", font(if (face != null) figmaFamily(face.family, face.font ?: n.font) else fam, l.lastOrNull { it.weight != null }?.weight ?: n.fontWeight, l.lastOrNull { it.italic != null }?.italic ?: n.italic))
                l.lastOrNull { it.color != null }?.let { put("fillPaints", listOf(solid(it.color!!, null, true))) }
                l.lastOrNull { it.decoration != null }?.let { put("textDecoration", deco(it.decoration!!) ?: "NONE") }
                l.lastOrNull { it.spacing != null }?.let { put("letterSpacing", mapOf("value" to it.spacing!! / (size ?: n.fontSize) * 100f, "units" to "PERCENT")) }
            }
        }
        return t
    }

    // ------------------------------------------------------------------ components

    private fun defs(n: Node, from: Int): List<Map<String, Any?>> = n.componentProps.mapIndexedNotNull { i, p ->
        // What a property is worth to begin with: as the layer tied to it stands in the main component
        fun find(x: Node): Node? = x.takeIf { it.propText == p.id || it.propVisible == p.id || it.propSwap == p.id } ?: tree[x.id].orEmpty().firstNotNullOfOrNull(::find)
        val tied = find(n)
        val (type, value, data) = when (p.type) {
            CompPropType.BOOLEAN -> Triple("BOOL", mapOf("boolValue" to (tied?.visible ?: true)), mapOf("value" to mapOf("boolValue" to (tied?.visible ?: true)), "dataType" to "BOOLEAN", "resolvedDataType" to "BOOLEAN"))
            CompPropType.TEXT -> plain(tied?.text.orEmpty()).let { Triple("TEXT", mapOf("textValue" to it), mapOf("value" to mapOf("textDataValue" to it), "dataType" to "TEXT_DATA", "resolvedDataType" to "TEXT_DATA")) }
            CompPropType.SWAP -> { val m = tied?.mainId?.takeIf { it in mains } ?: return@mapIndexedNotNull null; Triple("INSTANCE_SWAP", mapOf("guidValue" to guidOf(m)), mapOf("value" to mapOf("symbolIdValue" to mapOf("guid" to guidOf(m))), "dataType" to "SYMBOL_ID", "resolvedDataType" to "SYMBOL_ID")) }
        }
        mapOf("id" to guidOf("prop:${p.id}"), "name" to p.name, "initialValue" to value, "sortPosition" to place(from + i), "type" to type, "preferredValues" to emptyMap<String, Any?>(), "varValue" to data)
    }

    private fun plain(s: String) = mapOf("characters" to s, "lines" to s.split('\n').map { mapOf("lineType" to "PLAIN", "styleId" to 0, "indentationLevel" to 0, "sourceDirectionality" to "AUTO", "listStartOffset" to 0, "isFirstLineOfList" to false) })

    /** Ties of a component's layer to the properties of the component. */
    private fun bindings(n: Node, r: Rec) {
        val ties = listOfNotNull(n.propVisible?.let { Triple("VISIBLE", it, "BOOLEAN") }, n.propText?.let { Triple("TEXT_DATA", it, "STRING") }, n.propSwap?.takeIf { n.mainId in mains }?.let { Triple("OVERRIDDEN_SYMBOL_ID", it, "SYMBOL_ID") }).filter { "prop:${it.second}" in ids || loose.not() }
        if (ties.isEmpty()) return
        r["componentPropRefs"] = ties.map { (f, id, _) -> mapOf("defID" to guidOf("prop:$id"), "componentPropNodeField" to f) }
        r["parameterConsumptionMap"] = mapOf("entries" to ties.map { (f, id, t) -> mapOf("variableData" to mapOf("value" to mapOf("propRefValue" to mapOf("defId" to guidOf("prop:$id"))), "dataType" to "PROP_REF", "resolvedDataType" to t), "variableField" to f) })
    }

    private fun treeWith(id: String): Map<String?, List<Node>> = if (loose) tree else pageOf.values.firstOrNull { t -> t.values.any { l -> l.any { it.id == id } } } ?: tree
    private val treeCache = HashMap<String, Map<String?, List<Node>>>()

    /** What of a layer's record an instance may say otherwise than its main component. */
    private val changeable = listOf("visible", "opacity", "blendMode", "fillPaints", "strokePaints", "strokeWeight", "borderStrokeWeightsIndependent", "borderTopWeight", "borderRightWeight", "borderBottomWeight", "borderLeftWeight", "strokeAlign", "strokeCap", "strokeJoin", "dashPattern", "effects", "cornerRadius", "rectangleTopLeftCornerRadius", "rectangleTopRightCornerRadius",
        "rectangleBottomRightCornerRadius", "rectangleBottomLeftCornerRadius", "rectangleCornerRadiiIndependent", "cornerSmoothing", "textData", "fontSize", "fontName", "lineHeight", "letterSpacing", "textCase", "textDecoration", "textAlignHorizontal", "paragraphSpacing",
        "stackMode", "stackSpacing", "stackHorizontalPadding", "stackVerticalPadding", "stackPaddingRight", "stackPaddingBottom", "stackPrimarySizing", "stackCounterSizing", "stackPrimaryAlignItems", "stackCounterAlignItems", "stackChildPrimaryGrow", "stackChildAlignSelf", "prototypeInteractions")

    private val instances = HashMap<String, Boolean>()

    /** Whether a layer (in [t]) goes as an instance: it is one, and like enough to its main component. */
    private fun isInstance(n: Node, t: Map<String?, List<Node>>): Boolean {
        val main = n.mainId?.takeIf { it in mains && it != n.id && !n.has3d() } ?: return false
        instances[n.id]?.let { return it }
        instances[n.id] = false // (a component in itself can't be)
        val was = tree
        tree = t
        val ok = instance(n, main, Mat.One) != null
        tree = was
        instances[n.id] = ok
        return ok
    }

    /**
     * An instance: the number of its main component and what is different in it. Null when it has grown too far from its main one
     * (other layers inside): then it goes as a frame of its own.
     */
    private fun instance(n: Node, mainId: String, around: Mat): Rec? { dry++; try { return compared(n, mainId, around) } finally { dry-- } }

    private fun compared(n: Node, mainId: String, around: Mat): Rec? {
        val main = byId[mainId] ?: return null
        val overrides = ArrayList<Any?>(); val derived = ArrayList<Any?>()
        fun same(a: Any?, b: Any?): Boolean = when {
            a is Float && b is Float -> abs(a - b) < 0.01f || a.isNaN() && b.isNaN()
            a is Map<*, *> && b is Map<*, *> -> (a.keys + b.keys).all { same(a[it], b[it]) }
            a is List<*> && b is List<*> -> a.size == b.size && a.indices.all { same(a[it], b[it]) }
            a is ByteArray && b is ByteArray -> a.contentEquals(b)
            else -> a == b
        }
        fun differs(mine: Rec, theirs: Rec): Rec {
            val d = rec()
            // (what the component has and the instance hasn't is said to be nothing)
            // (every reaction has a number of its own: they are alike by what they do)
            fun what(k: String, v: Any?): Any? = if (k != "prototypeInteractions") v else (v as? List<*>)?.map { r -> (r as? Map<*, *>)?.minus("id") }
            for (k in changeable) if (!same(what(k, mine[k]), what(k, theirs[k]))) (mine[k] ?: NOTHING[k])?.let { d[k] = it }
            return d
        }
        val path = ArrayList<Any?>()
        /** [mine] inside the instance is [theirs] of the component; [tm] is the tree the latter is in. False: they are not alike. */
        fun compare(mine: Node, theirs: Node, tm: Map<String?, List<Node>>, depth: Int): Boolean {
            if (depth > 12) return false
            val a = tree[mine.id].orEmpty(); val b = tm[theirs.id].orEmpty()
            if (a.size != b.size) return false
            for (i in a.indices) {
                val x = a[i]; val y = b[i]
                val nested = isInstance(y, tm)
                if (x.type != y.type || x.has3d() || y.has3d() || (x.mainId != null) != (y.mainId != null)) return false
                val rx = fields(x, mine.world()); val old = tree; tree = tm; val ry = fields(y, theirs.world()); tree = old
                val inner = x.mainId
                val d = differs(rx, ry)
                val swapped = inner != y.mainId
                if (swapped && (!nested || inner!! !in mains)) return false
                if (swapped) d["overriddenSymbolID"] = guidOf(inner!!)
                if (nested) { val v = assignments(x, byId.getValue(inner!!), tree); if (v.isNotEmpty() && (swapped || !same(v, assignments(y, byId.getValue(inner), tm)))) d["componentPropAssignments"] = v }
                val guids = path + guidOf(y.id)
                if (d.isNotEmpty()) overrides += rec("guidPath" to mapOf("guids" to guids)).apply { putAll(d) }
                if (!same(rx["size"], ry["size"]) || !same(rx["transform"], ry["transform"])) derived += rec("guidPath" to mapOf("guids" to guids), "size" to rx["size"], "transform" to rx["transform"])
                val ok = if (nested) {
                    // Inside another instance layers are called by the numbers of its own main component; only instances are named on the way to a layer, not frames and groups
                    val im = byId.getValue(inner!!); val t = treeCache.getOrPut(inner) { treeWith(inner) }
                    path += guidOf(y.id)
                    compareInner(x, if (swapped) im else y, if (swapped) t else tm, im, t, depth + 1, path, overrides, derived, ::differs, ::same).also { path.removeAt(path.size - 1) }
                } else if (x.type == NodeType.PATH || x.type == NodeType.LINE) x.segs == y.segs && x.points.size == y.points.size || abs(x.w - y.w) < 0.01f && abs(x.h - y.h) < 0.01f
                else compare(x, y, tm, depth + 1)
                if (!ok) return false
            }
            return true
        }
        val tm = treeCache.getOrPut(mainId) { treeWith(mainId) }
        val r = fields(n, around)
        val ok = compare(n, main, tm, 0)
        if (!ok) return null
        r["type"] = "INSTANCE"
        r.remove("isSymbolPublishable"); r.remove("componentPropDefs"); r.remove("variantPropSpecs")
        r["symbolData"] = mapOf("symbolID" to guidOf(mainId), "symbolOverrides" to overrides, "uniformScaleFactor" to 1f)
        r["derivedSymbolData"] = derived
        assignments(n, main, tree).takeIf { it.isNotEmpty() }?.let { r["componentPropAssignments"] = it }
        return r
    }

    /** What the properties of component [main] are set to in its instance [n]: as the layers tied to them are now. */
    private fun assignments(n: Node, main: Node, t: Map<String?, List<Node>>): List<Map<String, Any?>> {
        val owner = main.parentId?.let { byId[it] }?.takeIf { it.isComponentSet } ?: main
        if (owner.componentProps.isEmpty()) return emptyList()
        fun find(x: Node, id: String): Node? = t[x.id].orEmpty().firstNotNullOfOrNull { k -> k.takeIf { it.propText == id || it.propVisible == id || it.propSwap == id } ?: find(k, id) }
        return owner.componentProps.mapNotNull { p ->
            val tied = find(n, p.id)
            val v = when (p.type) { CompPropType.BOOLEAN -> tied?.visible?.toString(); CompPropType.TEXT -> tied?.text; CompPropType.SWAP -> tied?.mainId } ?: n.propValues[p.id] ?: return@mapNotNull null
            val (value, data) = when (p.type) {
                CompPropType.BOOLEAN -> mapOf("boolValue" to (v == "true")) to mapOf("value" to mapOf("boolValue" to (v == "true")), "dataType" to "BOOLEAN", "resolvedDataType" to "BOOLEAN")
                CompPropType.TEXT -> (if (tied != null && tied.spans.isNotEmpty() && tied.text == v) letters(tied, figmaFamily(tied.fontFamily, tied.font)) else plain(v)).let { mapOf("textValue" to it) to mapOf("value" to mapOf("textDataValue" to it), "dataType" to "TEXT_DATA", "resolvedDataType" to "TEXT_DATA") }
                CompPropType.SWAP -> { if (v !in mains) return@mapNotNull null; mapOf("guidValue" to guidOf(v)) to mapOf("value" to mapOf("symbolIdValue" to mapOf("guid" to guidOf(v))), "dataType" to "SYMBOL_ID", "resolvedDataType" to "SYMBOL_ID") }
            }
            mapOf("defID" to guidOf("prop:${p.id}"), "value" to value, "varValue" to data)
        }
    }

    /** The same for the layers of an instance inside an instance: [mine] against [theirs], called by the numbers in [main]. */
    private fun compareInner(
        mine: Node, theirs: Node, tt: Map<String?, List<Node>>, main: Node, tm: Map<String?, List<Node>>, depth: Int, path: ArrayList<Any?>, overrides: ArrayList<Any?>, derived: ArrayList<Any?>,
        differs: (Rec, Rec) -> Rec, same: (Any?, Any?) -> Boolean,
    ): Boolean {
        if (depth > 12) return false
        val a = tree[mine.id].orEmpty(); val b = tt[theirs.id].orEmpty(); val c = tm[main.id].orEmpty()
        if (a.size != b.size || a.size != c.size) return false
        for (i in a.indices) {
            val x = a[i]; val y = b[i]; val z = c[i]
            val nested = isInstance(z, tm)
            if (x.type != y.type || x.type != z.type || x.has3d() || (x.mainId != null) != (y.mainId != null)) return false
            val rx = fields(x, mine.world()); val old = tree; tree = tt; val ry = fields(y, theirs.world()); tree = old
            val inner = x.mainId; val swapped = inner != y.mainId
            if (nested && inner !in mains || !nested && inner != z.mainId) return false
            val d = differs(rx, ry)
            if (swapped) d["overriddenSymbolID"] = guidOf(inner!!)
            if (nested) { val v = assignments(x, byId.getValue(inner!!), tree); if (v.isNotEmpty() && (swapped || !same(v, assignments(y, byId.getValue(inner), tt)))) d["componentPropAssignments"] = v }
            val guids = path + guidOf(z.id)
            if (d.isNotEmpty()) overrides += rec("guidPath" to mapOf("guids" to guids)).apply { putAll(d) }
            if (!same(rx["size"], ry["size"]) || !same(rx["transform"], ry["transform"])) derived += rec("guidPath" to mapOf("guids" to guids), "size" to rx["size"], "transform" to rx["transform"])
            val ok = if (nested) {
                val im = byId.getValue(inner!!); val t = treeCache.getOrPut(inner) { treeWith(inner) }
                path += guidOf(z.id)
                compareInner(x, if (swapped) im else y, if (swapped) t else tt, im, t, depth + 1, path, overrides, derived, differs, same).also { path.removeAt(path.size - 1) }
            } else compareInner(x, y, tt, z, tm, depth + 1, path, overrides, derived, differs, same)
            if (!ok) return false
        }
        return true
    }

    // ------------------------------------------------------------------ colours and styles of the file

    private fun variables() {
        if (doc.colorVars.isEmpty() || doc.varModes.isEmpty()) return
        val set = guidOf("colours")
        emit(rec("guid" to set, "phase" to "CREATED", "parentIndex" to mapOf("guid" to hidden, "position" to place(0)), "type" to "VARIABLE_SET", "name" to "Colors", "isPublishable" to true, "visible" to false, "opacity" to 0f, "strokeWeight" to 0f, "strokeAlign" to "CENTER", "strokeJoin" to "BEVEL",
            "variableSetModes" to doc.varModes.mapIndexed { i, m -> mapOf("id" to guidOf("mode:${m.id}"), "name" to m.name, "sortPosition" to place(i)) }))
        doc.colorVars.forEachIndexed { i, v ->
            varIds[v.id] = ids.getOrPut("var:${v.id}") { next++ }
            emit(rec("guid" to guidOf("var:${v.id}"), "phase" to "CREATED", "parentIndex" to mapOf("guid" to hidden, "position" to place(1 + i)), "type" to "VARIABLE", "name" to v.name, "isPublishable" to true, "sortPosition" to place(i), "visible" to false, "opacity" to 0f,
                "strokeWeight" to 0f, "strokeAlign" to "CENTER", "strokeJoin" to "BEVEL", "variableSetID" to mapOf("guid" to set), "variableResolvedType" to "COLOR", "variableScopes" to listOf("ALL_SCOPES"),
                "variableDataValues" to mapOf("entries" to doc.varModes.mapNotNull { m -> (v.values[m.id] ?: v.values.values.firstOrNull())?.let { mapOf("modeID" to guidOf("mode:${m.id}"), "variableData" to mapOf("value" to mapOf("colorValue" to color(it)), "dataType" to "COLOR", "resolvedDataType" to "COLOR")) } })))
        }
    }

    private fun styles() {
        var at = 5000
        for (s in doc.styles) {
            val n = s.look
            fun put(kind: String, type: String, r: Rec) {
                emit(rec("guid" to guid(next++), "phase" to "CREATED", "parentIndex" to mapOf("guid" to hidden, "position" to place(at)), "type" to type, "name" to s.name, "isPublishable" to true, "styleType" to kind, "sortPosition" to place(at++), "visible" to true, "opacity" to 1f,
                    "size" to mapOf("x" to 100f, "y" to 100f), "transform" to matrix(Mat.One), "strokeWeight" to 1f, "strokeAlign" to "INSIDE", "strokeJoin" to "MITER").apply { putAll(r) })
            }
            if (n.type == NodeType.TEXT) { put("TEXT", "TEXT", rec().also { text(n.copy(text = "Ag", spans = emptyList(), name = s.name), it); it.remove("type"); it["autoRename"] = false }) ; continue }
            n.fills.mapNotNull { paint(it, n) }.takeIf { it.isNotEmpty() }?.let { put("FILL", "ROUNDED_RECTANGLE", rec("fillPaints" to it)) }
            n.allEffects().mapNotNull(::effect).takeIf { it.isNotEmpty() }?.let { put("EFFECT", "ROUNDED_RECTANGLE", rec("effects" to it)) }
        }
    }

    // ------------------------------------------------------------------ prototype

    private fun interactions(n: Node): List<Any?> = n.allInteractions.mapNotNull { r0 ->
        val r = r0.canonical()
        val event = when (r.trigger) {
            ProtoTrigger.TAP -> "ON_CLICK"; ProtoTrigger.LONG_PRESS, ProtoTrigger.PRESS -> "ON_PRESS"; ProtoTrigger.DRAG -> "DRAG"; ProtoTrigger.HOVER -> "ON_HOVER"; ProtoTrigger.MOUSE_ENTER -> "MOUSE_ENTER"; ProtoTrigger.MOUSE_LEAVE -> "MOUSE_LEAVE"
            ProtoTrigger.TOUCH_DOWN -> "MOUSE_DOWN"; ProtoTrigger.TOUCH_UP -> "MOUSE_UP"; ProtoTrigger.AFTER_DELAY -> "AFTER_TIMEOUT"; ProtoTrigger.VIDEO_END -> "ON_MEDIA_END"; ProtoTrigger.KEY -> return@mapNotNull null
        }
        val a = action(r) ?: return@mapNotNull null
        mapOf("id" to guid(next++), "event" to rec("interactionType" to event, "transitionTimeout" to (if (r.trigger == ProtoTrigger.AFTER_DELAY) r.delay / 1000f else null)), "actions" to listOf(a), "isDeleted" to false)
    }

    private fun action(r: Reaction): Rec? {
        val o = rec()
        fun to(nav: String): Boolean { val t = r.target?.takeIf { it in byId } ?: return false; o["connectionType"] = "INTERNAL_NODE"; o["navigationType"] = nav; o["transitionNodeID"] = guidOf(t); return true }
        val ok = when (r.action) {
            ProtoAction.NAVIGATE -> to("NAVIGATE"); ProtoAction.OPEN_OVERLAY -> to("OVERLAY"); ProtoAction.SWAP_OVERLAY -> to("SWAP"); ProtoAction.SCROLL_TO -> to("SCROLL_TO"); ProtoAction.CHANGE_TO -> to("SWAP_STATE")
            ProtoAction.BACK -> { o["connectionType"] = "BACK"; true }; ProtoAction.CLOSE_OVERLAY -> { o["connectionType"] = "CLOSE"; true }
            ProtoAction.OPEN_URL -> { o["connectionType"] = "URL"; o["connectionURL"] = r.url; true }
            else -> false
        }
        if (!ok) return null
        val side = when (r.dir) { ProtoDir.LEFT -> "RIGHT"; ProtoDir.RIGHT -> "LEFT"; ProtoDir.UP -> "BOTTOM"; ProtoDir.DOWN -> "TOP" } // it comes from the side it moves away from
        o["transitionType"] = when (r.anim) {
            ProtoAnim.INSTANT -> "INSTANT_TRANSITION"; ProtoAnim.DISSOLVE, ProtoAnim.SCALE -> "DISSOLVE"; ProtoAnim.SMART -> "SMART_ANIMATE"; ProtoAnim.PUSH -> "PUSH_FROM_$side"; ProtoAnim.MOVE_IN -> "MOVE_FROM_$side"
            ProtoAnim.MOVE_OUT -> "MOVE_OUT_TO_${r.dir.toSide()}"; ProtoAnim.SLIDE_OUT -> "SLIDE_OUT_TO_${r.dir.toSide()}"; else -> "SLIDE_FROM_$side"
        }
        o["transitionDuration"] = r.duration / 1000f
        o["easingType"] = when (r.easing) {
            ProtoEasing.LINEAR -> "LINEAR"; ProtoEasing.EASE_IN -> "IN_CUBIC"; ProtoEasing.EASE_OUT -> "OUT_CUBIC"; ProtoEasing.EASE_IN_OUT -> "INOUT_CUBIC"; ProtoEasing.EASE_IN_BACK -> "IN_BACK_CUBIC"; ProtoEasing.EASE_OUT_BACK -> "OUT_BACK_CUBIC"
            ProtoEasing.EASE_IN_OUT_BACK -> "INOUT_BACK_CUBIC"; ProtoEasing.CUSTOM_BEZIER -> "CUSTOM_CUBIC"; ProtoEasing.GENTLE -> "GENTLE_SPRING"; ProtoEasing.QUICK -> "SPRING_PRESET_ONE"; ProtoEasing.BOUNCY -> "SPRING_PRESET_TWO"; ProtoEasing.SLOW -> "SPRING_PRESET_THREE"; ProtoEasing.CUSTOM_SPRING -> "CUSTOM_SPRING"
        }
        if (r.easing == ProtoEasing.CUSTOM_BEZIER && r.bezier.size == 4) o["easingFunction"] = r.bezier
        if (r.easing == ProtoEasing.CUSTOM_SPRING && r.spring.size == 3) o["easingFunction"] = listOf(r.spring[2], r.spring[0], r.spring[1], 0f)
        if (r.smartMatch) o["transitionShouldSmartAnimate"] = true
        return o
    }

    private fun ProtoDir.toSide() = when (this) { ProtoDir.LEFT -> "LEFT"; ProtoDir.RIGHT -> "RIGHT"; ProtoDir.UP -> "TOP"; ProtoDir.DOWN -> "BOTTOM" }

    private companion object {
        const val RAD = (PI / 180.0).toFloat()
        /** The longest side of a picture Figma takes. */
        const val MOST = 4096
        val NOTHING: Map<String, Any> = listOf("fillPaints", "strokePaints", "effects", "dashPattern", "prototypeInteractions").associateWith { emptyList<Any?>() } +
            listOf("cornerRadius", "rectangleTopLeftCornerRadius", "rectangleTopRightCornerRadius", "rectangleBottomRightCornerRadius", "rectangleBottomLeftCornerRadius", "cornerSmoothing", "stackChildPrimaryGrow", "paragraphSpacing", "stackSpacing").associateWith { 0f } +
            mapOf("textCase" to "ORIGINAL", "textDecoration" to "NONE", "blendMode" to "PASS_THROUGH", "stackChildAlignSelf" to "AUTO", "strokeCap" to "NONE", "stackMode" to "NONE", "rectangleCornerRadiiIndependent" to false, "borderStrokeWeightsIndependent" to false)
    }
}

/** Where the layer's own corner is and how it is turned, on the page. */
internal fun Node.world(): Mat {
    if (type == NodeType.GROUP) return Mat(1.0, 0.0, x.toDouble(), 0.0, 1.0, y.toDouble())
    if (straight()) {
        val a = points[0]; val b = points[1]; val t = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
        return Mat(cos(t), -sin(t), (x + a.x).toDouble(), sin(t), cos(t), (y + a.y).toDouble())
    }
    val r = rotation * PI / 180.0; val c = center()
    val mirrored = type == NodeType.TEXT || type == NodeType.IMAGE
    val sx = if (mirrored && flipX) -1.0 else 1.0; val sy = if (mirrored && flipY) -1.0 else 1.0
    val m = Mat(cos(r) * sx, -sin(r) * sy, 0.0, sin(r) * sx, cos(r) * sy, 0.0)
    return Mat(m.a, m.c, c.x - m.x(w / 2.0, h / 2.0), m.b, m.d, c.y - m.y(w / 2.0, h / 2.0))
}

internal fun Node.straight() = type == NodeType.LINE && points.size == 2 && points.none { it.hasHandles } && rotation == 0f && !arrowEnd && !arrowStart

/** The family a text of this app is set in, as Figma would call it. */
internal fun figmaFamily(name: String?, kind: FontKind): String = when {
    name == ONE_FONT -> "Figtree"
    name != null -> name
    else -> when (kind) { FontKind.SANS -> if (app.maket.platform.isDesktopPlatform) "Roboto" else "Google Sans"; FontKind.ROBOTO -> "Roboto"; FontKind.SERIF -> "Noto Serif"; FontKind.MONO -> "Roboto Mono"; FontKind.CURSIVE -> "Dancing Script" }
}

/** The faces' names as Figma's own list has them: most families run the words together, Inter doesn't. */
internal fun figmaStyle(family: String, weight: Int, italic: Boolean): String {
    val apart = family == "Inter" || family == "Inter Tight" || family == "Inter Display"
    val w = when ((weight + 50) / 100 * 100) { in 0..100 -> "Thin"; 200 -> if (apart) "Extra Light" else "ExtraLight"; 300 -> "Light"; 400 -> "Regular"; 500 -> "Medium"; 600 -> if (apart) "Semi Bold" else if (family.startsWith("SF ")) "Semibold" else "SemiBold"; 700 -> "Bold"; 800 -> if (apart) "Extra Bold" else "ExtraBold"; else -> "Black" }
    return if (!italic) w else if (w == "Regular") "Italic" else "$w Italic"
}
