// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import app.maket.editor.FontFile
import app.maket.figma.Fields
import app.maket.figma.FigmaFile
import app.maket.figma.FigmaJson
import app.maket.figma.FigmaRead
import app.maket.figma.FigmaWrite
import app.maket.figma.Made
import app.maket.figma.Mat
import app.maket.figma.figmaFamily
import app.maket.figma.figmaStyle
import app.maket.figma.knownFamily
import app.maket.figma.knownKind
import app.maket.figma.straight
import app.maket.model.AutoLayout
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.FontKind
import app.maket.model.ImageAdjust
import app.maket.model.ImageScale
import app.maket.model.LayerBlend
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
import app.maket.model.Seg
import app.maket.model.SizeLimits
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.TextSpan
import app.maket.model.allEffects
import app.maket.model.allInteractions
import app.maket.model.canonical
import app.maket.model.withInteractions
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * A layer said the way Figma's plugins know layers, and back: colours from 0 to 1, paints with their matrices, texts as runs of letters
 * that look alike, auto layout by its many names.
 */

// ---------------------------------------------------------------- reading

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray).orEmpty()
internal fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull
internal fun JsonElement?.num(): Float? = (this as? JsonPrimitive)?.floatOrNull?.takeIf { it.isFinite() }
internal fun JsonElement?.yes(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
internal fun JsonObject.s(k: String): String? = get(k).str()
internal fun JsonObject.f(k: String): Float? = get(k).num()
internal fun JsonObject.b(k: String): Boolean? = get(k).yes()

// ---------------------------------------------------------------- writing

/** JSON put together by hand: thousands of layers go through here at a time. */
internal class Say(size: Int = 256) {
    val out = StringBuilder(size)
    private var first = true
    private fun sep() { if (first) first = false else out.append(',') }
    fun obj(k: String? = null, body: Say.() -> Unit): Say { head(k); out.append('{'); first = true; body(); out.append('}'); first = false; return this }
    fun list(k: String? = null, body: Say.() -> Unit): Say { head(k); out.append('['); first = true; body(); out.append(']'); first = false; return this }
    fun head(k: String?) { sep(); if (k != null) { quote(k); out.append(':') } }
    fun put(k: String?, v: String?) { head(k); if (v == null) out.append("null") else quote(v) }
    fun put(k: String?, v: Boolean) { head(k); out.append(v) }
    fun put(k: String?, v: Int) { head(k); out.append(v) }
    fun put(k: String?, v: Float) { head(k); number(v) }
    /** Ready JSON. */
    fun raw(k: String?, v: String) { head(k); out.append(v) }
    private fun number(v: Float) { val n = v.toLong(); if (v == n.toFloat() && abs(v) < 1e9f) out.append(n) else if (v.isFinite()) out.append(v.toString()) else out.append("null") }
    private fun quote(s: String) {
        out.append('"')
        for (c in s) when {
            c == '"' || c == '\\' -> out.append('\\').append(c)
            c == '\n' -> out.append("\\n"); c == '\r' -> out.append("\\r"); c == '\t' -> out.append("\\t")
            c < ' ' || c == '\u2028' || c == '\u2029' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> out.append(c)
        }
        out.append('"')
    }
    override fun toString() = out.toString()
}

/** Whole numbers stay whole: 100.00001 is 100. */
internal fun tidy(v: Double): Float { val r = kotlin.math.round(v * 10000.0) / 10000.0; return r.toFloat() }

internal fun Say.color(k: String?, c: Long, alpha: Boolean) = obj(k) {
    put("r", ((c shr 16) and 0xFF) / 255f); put("g", ((c shr 8) and 0xFF) / 255f); put("b", (c and 0xFF) / 255f)
    if (alpha) put("a", ((c shr 24) and 0xFF) / 255f)
}
internal fun colorOf(o: JsonObject?, opacity: Float = 1f): Long {
    if (o == null) return 0xFF000000L
    fun ch(k: String) = ((o.f(k) ?: 0f).coerceIn(0f, 1f) * 255f).roundToInt().toLong()
    val a = ((o.f("a") ?: 1f) * opacity).coerceIn(0f, 1f)
    return ((a * 255f).roundToInt().toLong() shl 24) or (ch("r") shl 16) or (ch("g") shl 8) or ch("b")
}

private fun Say.matrix(k: String, m: Mat) = list(k) { list { put(null, tidy6(m.a)); put(null, tidy6(m.c)); put(null, tidy6(m.e)) }; list { put(null, tidy6(m.b)); put(null, tidy6(m.d)); put(null, tidy6(m.f)) } }
private fun tidy6(v: Double): Float = (kotlin.math.round(v * 1e6) / 1e6).toFloat()
private fun matrixOf(e: JsonElement?): Mat? = e.arr().takeIf { it.size >= 2 }?.map { r -> r.arr().map { (it as? JsonPrimitive)?.doubleOrNull ?: 0.0 } }?.takeIf { it[0].size >= 3 && it[1].size >= 3 }?.let { (x, y) -> Mat(x[0], x[1], x[2], y[0], y[1], y[2]) }

/** Puts layers of one design into words and back. */
internal class Shapes(doc: Document) {
    private val write = FigmaWrite(doc)
    private val read = FigmaRead(FigmaFile("", emptyList(), emptyList(), emptyMap()))
    private val json = FigmaJson()

    // ---------------------------------------------------------------- paints

    private fun Say.head(type: String, visible: Boolean, opacity: Float) { put("type", type); put("visible", visible); put("opacity", tidy6(opacity.toDouble())); put("blendMode", "NORMAL") }

    private fun Say.solid(c: Long, varId: String?, visible: Boolean) = obj {
        head("SOLID", visible, ((c shr 24) and 0xFF) / 255f)
        color("color", c, false)
        obj("boundVariables") { if (varId != null) obj("color") { put("type", "VARIABLE_ALIAS"); put("id", varId) } }
    }

    private fun Say.picture(id: String?, mode: Int, visible: Boolean, opacity: Float, turn: Int, tile: Float, place: Mat?, a: ImageAdjust?) = obj {
        head("IMAGE", visible, opacity)
        put("scaleMode", if (place != null || mode == 2) "CROP" else when (mode) { 1 -> "FIT"; 3 -> "TILE"; else -> "FILL" })
        put("imageHash", id)
        if (place != null || mode == 2) matrix("imageTransform", place?.inverse() ?: Mat.One) else put("rotation", turn * -90 % 360)
        if (mode == 3) put("scalingFactor", tile)
        obj("filters") { put("exposure", (a?.exposure ?: 0f) / 100f); put("contrast", (a?.contrast ?: 0f) / 100f); put("saturation", (a?.saturation ?: 0f) / 100f); put("temperature", (a?.temperature ?: 0f) / 100f); put("tint", (a?.tint ?: 0f) / 100f); put("highlights", (a?.highlights ?: 0f) / 100f); put("shadows", (a?.shadows ?: 0f) / 100f) }
    }

    fun Say.paint(f: Fill, n: Node) {
        when (f.type) {
            FillType.SOLID -> solid(f.color, f.varId, f.visible)
            FillType.IMAGE -> picture(f.imageId, f.imageMode, f.visible, f.opacity, f.turn, f.tile, f.place.takeIf { it.size == 6 }?.map { it.toDouble() }?.let { Mat(it[0], it[1], it[2], it[3], it[4], it[5]) }, f.adjust)
            else -> obj {
                val r = write.paint(f, n)!!
                head(r["type"] as String, f.visible, f.opacity)
                list("gradientStops") { for (s in f.stops.ifEmpty { listOf(app.maket.model.GradientStop(0f, f.color), app.maket.model.GradientStop(1f, f.color and 0x00FFFFFFL)) }) obj { put("position", s.pos); color("color", s.color, true); obj("boundVariables") {} } }
                val m = r["transform"] as Map<*, *>
                fun v(k: String) = (m[k] as Number).toDouble()
                matrix("gradientTransform", Mat(v("m00"), v("m01"), v("m02"), v("m10"), v("m11"), v("m12")))
            }
        }
    }

    private fun said(f: Fill, n: Node): String = Say().apply { paint(f, n) }.toString()

    fun paintOf(p: JsonObject, w: Float, h: Float): Fill? {
        val type = p.s("type") ?: return null
        val on = p.b("visible") != false; val o = (p.f("opacity") ?: 1f).coerceIn(0f, 1f)
        return when {
            type == "SOLID" -> Fill(colorOf(p["color"].obj(), o), on, varId = p["boundVariables"].obj()?.get("color").obj()?.s("id"))
            type.startsWith("GRADIENT") -> {
                val m = matrixOf(p["gradientTransform"]) ?: Mat.One
                read.paint(Made(mapOf(
                    "type" to type, "visible" to on, "opacity" to o, "transform" to fields(m),
                    "stops" to p["gradientStops"].arr().mapNotNull { it.obj() }.map { s -> Made(mapOf("position" to s.f("position"), "color" to channels(s["color"].obj()))) },
                )), w, h, null)
            }
            type == "IMAGE" || type == "VIDEO" -> {
                val crop = p.s("scaleMode") == "CROP"
                val back = if (crop) matrixOf(p["imageTransform"])?.inverse() else null
                val whole = back == null || abs(back.a - 1) < 0.001 && abs(back.d - 1) < 0.001 && abs(back.e) < 0.001 && abs(back.f) < 0.001 && abs(back.b) < 0.001 && abs(back.c) < 0.001
                val a = p["filters"].obj()?.let { f ->
                    fun v(k: String) = ((f.f(k) ?: 0f) * 100f).coerceIn(-100f, 100f)
                    ImageAdjust(v("exposure"), v("contrast"), v("saturation"), v("temperature"), v("tint"), v("highlights"), v("shadows")) }?.takeIf { !it.isZero }
                Fill(0xFFD9D9D9L, on, FillType.IMAGE, imageId = p.s("imageHash"), opacity = o, adjust = a, turn = ((-(p.f("rotation") ?: 0f) / 90f).roundToInt() % 4 + 4) % 4, tile = (p.f("scalingFactor") ?: 1f).coerceIn(0.01f, 20f),
                    imageMode = when (p.s("scaleMode")) { "FIT" -> 1; "CROP" -> 2; "TILE" -> 3; else -> 0 }, place = if (whole) emptyList() else back!!.run { listOf(a(), c(), e(), b(), d(), f()) })
            }
            else -> null
        }
    }
    private fun Mat.a() = a.toFloat(); private fun Mat.b() = b.toFloat(); private fun Mat.c() = c.toFloat(); private fun Mat.d() = d.toFloat(); private fun Mat.e() = e.toFloat(); private fun Mat.f() = f.toFloat()
    private fun fields(m: Mat): Fields = Made(mapOf("m00" to m.a(), "m01" to m.c(), "m02" to m.e(), "m10" to m.b(), "m11" to m.d(), "m12" to m.f()))
    private fun channels(o: JsonObject?): Fields = Made(mapOf("r" to (o?.f("r") ?: 0f), "g" to (o?.f("g") ?: 0f), "b" to (o?.f("b") ?: 0f), "a" to (o?.f("a") ?: 1f)))

    /** Paints as they were said; one that is said just as it was read is the very same one (what Figma has no words for stays in it). */
    private fun paints(list: List<JsonElement>, was: List<Fill>, n: Node): List<Fill> = list.mapIndexedNotNull { i, e ->
        val o = e.obj() ?: return@mapIndexedNotNull null
        was.getOrNull(i)?.takeIf { it.type != FillType.SOLID && it.type != FillType.IMAGE && kotlinx.serialization.json.Json.parseToJsonElement(said(it, n)) == o } ?: paintOf(o, n.w, n.h)
    }

    fun Say.fills(k: String, n: Node) = list(k) {
        if (n.type == NodeType.IMAGE) picture(n.imageId, when (n.imageScale) { ImageScale.FIT -> 1; ImageScale.STRETCH -> 2; ImageScale.TILE -> 3; else -> 0 }, true, n.imageOpacity, n.imageTurn, n.imageTile,
            if (n.imageScale == ImageScale.CROP && n.imgW > 0f && n.w > 0f && n.h > 0f) Mat((n.imgW / n.w).toDouble(), 0.0, (n.imgX / n.w).toDouble(), 0.0, (n.imgH / n.h).toDouble(), (n.imgY / n.h).toDouble()) else null,
            (n.adjust ?: ImageAdjust()).copy(exposure = n.exposure, contrast = n.contrast, saturation = n.saturation, temperature = n.temperature))
        else for (f in n.fills) paint(f, n)
    }

    private fun withFills(n: Node, list: List<JsonElement>): Node {
        val own = if (n.type == NodeType.IMAGE) emptyList() else n.fills
        val f = paints(list, own, n)
        if (n.type != NodeType.IMAGE && n.type != NodeType.RECT) return n.copy(fills = f)
        // A rectangle that is only a picture is a picture layer here
        val p = f.singleOrNull()?.takeIf { it.type == FillType.IMAGE && it.visible && (it.place.isEmpty() || abs(it.place[1]) < 0.001f && abs(it.place[3]) < 0.001f && it.place[0] > 0f && it.place[4] > 0f) && it.imageId != null }
        if (p == null) return n.copy(type = NodeType.RECT, fills = f, imageId = null, video = null, adjust = null, exposure = 0f, contrast = 0f, saturation = 0f, temperature = 0f, imageOpacity = 1f, imageTurn = 0, imageTile = 1f, imageScale = ImageScale.FILL)
        val a = p.adjust
        val out = n.copy(type = NodeType.IMAGE, fills = emptyList(), imageId = p.imageId, video = n.video.takeIf { p.imageId == n.imageId }, imageOpacity = p.opacity, imageTurn = p.turn, imageTile = p.tile,
            exposure = a?.exposure ?: 0f, contrast = a?.contrast ?: 0f, saturation = a?.saturation ?: 0f, temperature = a?.temperature ?: 0f, adjust = a?.copy(exposure = 0f, contrast = 0f, saturation = 0f, temperature = 0f)?.takeIf { !it.isZero },
            imageScale = when (p.imageMode) { 1 -> ImageScale.FIT; 2 -> ImageScale.STRETCH; 3 -> ImageScale.TILE; else -> ImageScale.FILL })
        return if (p.place.isEmpty()) out else out.copy(imageScale = ImageScale.CROP, imgX = p.place[2] * n.w, imgY = p.place[5] * n.h, imgW = p.place[0] * n.w, imgH = p.place[4] * n.h)
    }

    // ---------------------------------------------------------------- effects

    private val foreign = setOf(EffectType.TINT, EffectType.LIGHT, EffectType.FILTER)

    fun Say.effects(k: String, list: List<Effect>) = list(k) {
        for (e in list) if (e.type !in foreign) obj {
            put("type", when (e.type) { EffectType.LAYER_BLUR -> "LAYER_BLUR"; else -> e.type.name }); put("visible", e.visible); put("radius", e.blur)
            when (e.type) {
                EffectType.DROP_SHADOW, EffectType.INNER_SHADOW -> { color("color", e.color, true); obj("offset") { put("x", e.x); put("y", e.y) }; put("spread", e.spread); put("blendMode", "NORMAL"); if (e.type == EffectType.DROP_SHADOW) put("showShadowBehindNode", !e.cut && !e.shape); obj("boundVariables") {} }
                EffectType.LAYER_BLUR, EffectType.BACKGROUND_BLUR -> {
                    put("blurType", if (e.progressive) "PROGRESSIVE" else "NORMAL")
                    if (e.progressive) {
                        fun at(k: String, p: Float) = obj(k) { val v = p / 100f; when (e.progDir) { 0 -> { put("x", 0.5f); put("y", v) }; 1 -> { put("x", 0.5f); put("y", 1f - v) }; 2 -> { put("x", v); put("y", 0.5f) }; else -> { put("x", 1f - v); put("y", 0.5f) } } }
                        put("startRadius", 0); at("startOffset", e.progStart); at("endOffset", e.progEnd)
                    }
                    obj("boundVariables") {}
                }
                EffectType.NOISE -> { put("noiseType", "MONOTONE"); color("color", e.color, true); put("noiseSize", e.size); put("density", e.density); put("blendMode", "NORMAL") }
                EffectType.GLASS -> { put("lightAngle", e.angle); put("lightIntensity", e.light / 100f); put("refraction", e.refraction / 100f); put("depth", e.depth); put("dispersion", e.dispersion / 100f); put("splay", e.splay / 100f) }
                else -> {}
            }
        }
    }

    fun effectsOf(list: List<JsonElement>, was: List<Effect>, n: Node): List<Effect> {
        val mine = was.filter { it.type !in foreign }
        val out = list.mapIndexedNotNull { i, e ->
            val o = e.obj() ?: return@mapIndexedNotNull null
            mine.getOrNull(i)?.let { old -> val t = Say().apply { effects("e", listOf(old)) }; if (kotlinx.serialization.json.Json.parseToJsonElement("{$t}").obj()?.get("e").arr().firstOrNull() == o) return@mapIndexedNotNull old }
            json.effect(o)?.let { read.effect(it, n.h, null) }?.let { x -> if (x.type == EffectType.DROP_SHADOW && o.b("showShadowBehindNode") != true) seen(x, n) else x }
        }
        return out + was.filter { it.type in foreign }
    }

    /** Figma's shadow falls from what is seen, and it isn't seen through the layer. */
    private fun seen(e: Effect, n: Node): Effect {
        if (n.type == NodeType.TEXT || n.type == NodeType.IMAGE) return e
        val paints = n.fills.filter { it.visible }
        if (n.type == NodeType.GROUP || n.type == NodeType.LINE || paints.isEmpty()) return e.copy(shape = true)
        val whole = paints.any { it.type == FillType.SOLID && (it.color ushr 24) == 0xFFL || it.type != FillType.SOLID && it.opacity > 0.99f && it.stops.all { s -> (s.color ushr 24) == 0xFFL } }
        return if (whole) e else e.copy(cut = true)
    }

    // ---------------------------------------------------------------- texts

    private class Look(val size: Float, val weight: Int, val italic: Boolean, val family: String?, val font: FontKind, val spacing: Float, val decoration: Int, val fills: List<Fill>)

    private fun Say.letters(l: Look, n: Node) = obj {
        val fam = figmaFamily(l.family, l.font)
        put("fontSize", l.size)
        obj("fontName") { put("family", fam); put("style", figmaStyle(fam, l.weight, l.italic)) }
        put("textCase", when (n.textCase) { 1 -> "UPPER"; 2 -> "LOWER"; 3 -> "TITLE"; else -> "ORIGINAL" })
        put("textDecoration", if (l.decoration and 1 != 0) "UNDERLINE" else if (l.decoration and 2 != 0) "STRIKETHROUGH" else "NONE")
        obj("letterSpacing") { put("unit", "PIXELS"); put("value", l.spacing) }
        obj("lineHeight") { if (n.lineHeight > 0f) { put("unit", "PIXELS"); put("value", n.lineHeight) } else put("unit", "AUTO") }
        list("fills") { for (f in l.fills) paint(f, n) }
    }

    fun Say.text(n: Node) {
        put("characters", n.text)
        put("textAlignHorizontal", n.textAlign.name); put("textAlignVertical", "TOP")
        put("textAutoResize", if (n.autoWidth) "WIDTH_AND_HEIGHT" else "HEIGHT")
        put("textTruncation", if (n.maxLines > 0) "ENDING" else "DISABLED")
        if (n.maxLines > 0) put("maxLines", n.maxLines) else put("maxLines", null)
        put("paragraphSpacing", n.paragraphGap); put("autoRename", n.name == n.text.lineSequence().firstOrNull()?.trim()?.take(48))
        list("runs") {
            val base = Look(n.fontSize, n.fontWeight, n.italic, n.fontFamily, n.font, n.letterSpacing, n.textDecoration, n.fills)
            if (n.spans.isEmpty() || n.text.isEmpty()) { list { put(null, n.text.length); letters(base, n) }; return@list }
            val cuts = (n.spans.flatMap { listOf(it.start, it.end) } + 0 + n.text.length).map { it.coerceIn(0, n.text.length) }.distinct().sorted()
            for (i in 0 until cuts.size - 1) {
                val a = cuts[i]; val on = n.spans.filter { a >= it.start && a < it.end }
                fun <T> last(f: (TextSpan) -> T?): T? = on.lastOrNull { f(it) != null }?.let(f)
                val face = on.lastOrNull { it.family != null || it.font != null }
                list {
                    put(null, cuts[i + 1] - a)
                    letters(if (on.isEmpty()) base else Look(last { it.size } ?: n.fontSize, last { it.weight } ?: n.fontWeight, last { it.italic } ?: n.italic, if (face != null) face.family else n.fontFamily, face?.font ?: n.font, last { it.spacing } ?: n.letterSpacing, last { it.decoration } ?: n.textDecoration,
                        last { it.color }?.let { listOf(Fill(it)) } ?: n.fills), n)
                }
            }
        }
    }

    private fun lookOf(o: JsonObject, n: Node): Look {
        val f = o["fontName"].obj(); val fam = f?.s("family"); val style = f?.s("style").orEmpty()
        val size = (o.f("fontSize") ?: 12f).coerceIn(1f, 5000f)
        val sp = o["letterSpacing"].obj()
        return Look(size, FontFile.weightOf(style) ?: 400, FontFile.italicOf(style), knownFamily(fam), knownKind(fam), (sp?.f("value") ?: 0f).let { if (sp?.s("unit") == "PERCENT") it / 100f * size else it },
            when (o.s("textDecoration")) { "UNDERLINE" -> 1; "STRIKETHROUGH" -> 2; else -> 0 }, paints(o["fills"].arr(), n.fills, n))
    }

    private fun withText(n: Node, o: JsonObject): Node {
        val runs = o["runs"].arr().map { r -> r.arr() }.mapNotNull { r -> (r.getOrNull(0).num()?.toInt() ?: return@mapNotNull null) to (r.getOrNull(1).obj() ?: return@mapNotNull null) }
        val first = runs.firstOrNull()?.second ?: return n
        val text = o.s("characters").orEmpty()
        // The look most letters have is the layer's own; the others are said over it
        val most = runs.groupBy({ it.second }, { it.first }).maxByOrNull { it.value.sum() }?.key ?: first
        val b = lookOf(most, n)
        val spans = ArrayList<TextSpan>(); var at = 0
        for ((len, r) in runs) {
            val end = min(text.length, at + len)
            if (r !== most && r != most && end > at) {
                val l = lookOf(r, n)
                val c = l.fills.firstOrNull { it.visible }?.let { if (it.type == FillType.SOLID) it.color else it.stops.firstOrNull()?.color }
                TextSpan(at, end, l.weight.takeIf { it != b.weight }, l.italic.takeIf { it != b.italic }, c?.takeIf { l.fills != b.fills }, l.size.takeIf { it != b.size }, l.decoration.takeIf { it != b.decoration },
                    l.family.takeIf { it != b.family }, if (l.family == null && b.family != null) l.font else null, l.spacing.takeIf { abs(it - b.spacing) > 0.001f }).takeIf { !it.isPlain }?.let { spans += it }
            }
            at = end
        }
        val lh = most["lineHeight"].obj()
        // (a layer has one height for all its lines here: where a line has letters of several sizes, the largest need theirs)
        val large = if ('\n' in text) b.size else runs.maxOf { it.second.f("fontSize") ?: b.size }
        val auto = o.s("textAutoResize")
        return n.copy(
            text = text, spans = spans, fontSize = b.size, fontWeight = b.weight, italic = b.italic, fontFamily = b.family, font = b.font, letterSpacing = b.spacing, textDecoration = b.decoration, fills = b.fills,
            textCase = when (most.s("textCase")) { "UPPER" -> 1; "LOWER" -> 2; "TITLE" -> 3; else -> 0 },
            lineHeight = when (lh?.s("unit")) { "PIXELS" -> lh.f("value") ?: 0f; "PERCENT" -> (lh.f("value") ?: 100f) / 100f * large; else -> 0f }.coerceAtLeast(0f),
            textAlign = when (o.s("textAlignHorizontal")) { "CENTER" -> TextAlignment.CENTER; "RIGHT" -> TextAlignment.RIGHT; else -> TextAlignment.LEFT },
            autoWidth = auto == "WIDTH_AND_HEIGHT", paragraphGap = o.f("paragraphSpacing") ?: 0f,
            maxLines = if (o.s("textTruncation") == "ENDING" || auto == "TRUNCATE") (o.f("maxLines")?.toInt() ?: if (auto == "TRUNCATE") 1 else 0) else 0,
        )
    }

    // ---------------------------------------------------------------- the whole layer

    private val sides = listOf("MIN", "MAX", "STRETCH", "CENTER", "SCALE")

    /** Everything but the layer's name, place and size. */
    fun Say.look(n: Node, parent: Node?, group: Boolean) {
        put("opacity", tidy6(n.opacity.toDouble())); put("blendMode", if (n.blend == LayerBlend.NORMAL) "PASS_THROUGH" else n.blend.name); put("isMask", n.isMask); put("maskType", "ALPHA")
        effects("effects", n.allEffects())
        put("constrainProportions", n.lockAspect)
        val pl = parent?.layout?.takeIf { it.direction != LayoutDirection.NONE }
        val along = if (pl?.direction == LayoutDirection.HORIZONTAL) n.fillW else n.fillH; val across = if (pl?.direction == LayoutDirection.HORIZONTAL) n.fillH else n.fillW
        put("layoutAlign", if (pl != null && across) "STRETCH" else "INHERIT"); put("layoutGrow", if (pl != null && along) 1 else 0); put("layoutPositioning", if (pl != null && n.absolute) "ABSOLUTE" else "AUTO")
        val lim = n.limits
        fun side(k: String, v: Float?) { if (v == null) put(k, null) else put(k, v) }
        side("minWidth", lim?.minW); side("maxWidth", lim?.maxW); side("minHeight", lim?.minH); side("maxHeight", lim?.maxH)
        reactions(n)
        if (n.varMode != null) put("varMode", n.varMode)
        if (n.propText != null || n.propVisible != null || n.propSwap != null) obj("componentPropertyReferences") { n.propVisible?.let { put("visible", ref(it)) }; n.propText?.let { put("characters", ref(it)) }; n.propSwap?.let { put("mainComponent", ref(it)) } }
        n.mainId?.let { put("main", it) }
        if (group) return
        obj("constraints") { put("horizontal", sides.getOrElse(n.constraintH) { "MIN" }); put("vertical", sides.getOrElse(n.constraintV) { "MIN" }) }
        if (n.type == NodeType.TEXT) text(n) else fills("fills", n)
        val s = n.strokes.filter { it.width > 0f }; val one = s.firstOrNull { it.visible } ?: s.firstOrNull()
        list("strokes") { for (k in s) k.paint?.takeIf { it.type != FillType.SOLID }?.let { paint(it.copy(visible = k.visible), n) } ?: solid(k.color, k.varId, k.visible) }
        put("strokeWeight", one?.width ?: 1f)
        put("strokeAlign", when (one?.align) { 0 -> "CENTER"; 2 -> "OUTSIDE"; else -> if (one == null && (n.type == NodeType.LINE || n.type == NodeType.PATH)) "CENTER" else "INSIDE" })
        put("strokeJoin", when (one?.let { if (it.join >= 0) it.join else if (it.round) 1 else 0 }) { 1 -> "ROUND"; 2 -> "BEVEL"; else -> "MITER" })
        put("strokeCap", if (n.arrowEnd || n.arrowStart) "ARROW_LINES" else when (one?.let { if (it.cap >= 0) it.cap else if (it.round) 1 else 0 }) { 1 -> "ROUND"; 2 -> "SQUARE"; else -> "NONE" })
        list("dashPattern") { if (one != null && one.dash > 0f) { put(null, one.dash); put(null, one.gap) } }
        if (n.type == NodeType.RECT || n.type == NodeType.IMAGE || n.type == NodeType.FRAME) {
            val c = List(4) { i -> n.cornerRadii.getOrNull(i)?.takeIf { it >= 0f } ?: n.cornerRadius }
            put("topLeftRadius", c[0]); put("topRightRadius", c[1]); put("bottomRightRadius", c[2]); put("bottomLeftRadius", c[3])
            val w = one?.sides?.takeIf { it.size == 4 }
            put("strokeTopWeight", w?.get(0) ?: one?.width ?: 1f); put("strokeRightWeight", w?.get(1) ?: one?.width ?: 1f); put("strokeBottomWeight", w?.get(2) ?: one?.width ?: 1f); put("strokeLeftWeight", w?.get(3) ?: one?.width ?: 1f)
        } else { put("cornerRadius", max(0f, n.cornerRadius)); val c = max(0f, n.cornerRadius); if (c > 0f) { put("topLeftRadius", c); put("topRightRadius", c); put("bottomRightRadius", c); put("bottomLeftRadius", c) } }
        put("cornerSmoothing", n.cornerSmoothing)
        when (n.type) {
            NodeType.ELLIPSE -> obj("arcData") { val r = kotlin.math.PI.toFloat() / 180f; put("startingAngle", n.arcStart * r); put("endingAngle", (n.arcStart + n.arcSweep) * r); put("innerRadius", n.arcRatio) }
            NodeType.POLYGON, NodeType.STAR -> { put("pointCount", n.sides); if (n.type == NodeType.STAR) put("innerRadius", n.innerRatio) }
            NodeType.FRAME -> {
                put("clipsContent", n.clip); put("overflowDirection", when (n.overflow) { 1 -> "VERTICAL"; 2 -> "HORIZONTAL"; 3 -> "BOTH"; else -> "NONE" })
                val l = n.layout?.takeIf { it.direction != LayoutDirection.NONE }
                val row = l?.direction == LayoutDirection.HORIZONTAL
                put("layoutMode", l?.direction?.name ?: "NONE")
                if (l != null) {
                    fun size(hug: Boolean) = if (hug) "AUTO" else "FIXED"
                    fun at(a: LayoutAlign) = when (a) { LayoutAlign.START -> "MIN"; LayoutAlign.CENTER -> "CENTER"; LayoutAlign.END -> "MAX" }
                    put("layoutWrap", if (l.wrap && row) "WRAP" else "NO_WRAP")
                    put("primaryAxisSizingMode", size(if (row) l.hugsW else l.hugsH)); put("counterAxisSizingMode", size(if (row) l.hugsH else l.hugsW))
                    put("primaryAxisAlignItems", if (l.spaceBetween) "SPACE_BETWEEN" else at(l.justify)); put("counterAxisAlignItems", at(l.align))
                    put("paddingLeft", l.paddingH); put("paddingRight", l.padX - l.paddingH); put("paddingTop", l.paddingV); put("paddingBottom", l.padY - l.paddingV)
                    put("itemSpacing", l.gap); if (l.crossGap != null) put("counterAxisSpacing", l.crossGap) else put("counterAxisSpacing", null)
                }
            }
            else -> {}
        }
    }

    /** "Label" and the number it is known under: "Label#12:3". */
    var propName: (String) -> String = { it }
    private fun ref(id: String) = propName(id)

    /** The layer [n] with what [o] says of it ([w], [h] — its size by then). */
    fun change(n0: Node, o: JsonObject, parent: Node?): Node {
        var n = n0
        if ("name" in o) n = n.copy(name = o.s("name").orEmpty(), visible = o.b("visible") != false, locked = o.b("locked") == true)
        if ("textAutoResize" in o && n.type == NodeType.TEXT) n = withText(n, o)
        if ("fills" in o && n.type != NodeType.TEXT) n = withFills(n, o["fills"].arr())
        if ("strokes" in o) n = withStrokes(n, o)
        if ("topLeftRadius" in o) {
            val c = listOf("topLeftRadius", "topRightRadius", "bottomRightRadius", "bottomLeftRadius").map { max(0f, o.f(it) ?: 0f) }
            n = n.copy(cornerRadius = if (c.all { it == c[0] }) c[0] else 0f, cornerRadii = if (c.all { it == c[0] }) emptyList() else c, cornerSmoothing = (o.f("cornerSmoothing") ?: 0f).coerceIn(0f, 1f))
        }
        if ("opacity" in o) n = n.copy(
            opacity = (o.f("opacity") ?: 1f).coerceIn(0f, 1f), isMask = o.b("isMask") == true,
            blend = when (val b = o.s("blendMode")) { null, "PASS_THROUGH", "NORMAL" -> LayerBlend.NORMAL; "LINEAR_BURN" -> LayerBlend.COLOR_BURN; "LINEAR_DODGE" -> LayerBlend.COLOR_DODGE; else -> LayerBlend.entries.firstOrNull { it.name == b } ?: LayerBlend.NORMAL },
        ).let { it.copy(effects = effectsOf(o["effects"].arr(), it.allEffects(), it), shadow = null) }
        if ("layoutMode" in o) n = n.copy(layout = layout(o, n.layout))
        if ("layoutGrow" in o) {
            val pl = parent?.layout?.takeIf { it.direction != LayoutDirection.NONE }
            val row = pl?.direction == LayoutDirection.HORIZONTAL
            val along = (o.f("layoutGrow") ?: 0f) > 0f; val across = o.s("layoutAlign") == "STRETCH"
            n = n.copy(fillW = pl != null && if (row) along else across, fillH = pl != null && if (row) across else along, absolute = o.s("layoutPositioning") == "ABSOLUTE",
                limits = SizeLimits(o.f("minWidth"), o.f("maxWidth"), o.f("minHeight"), o.f("maxHeight")).takeIf { !it.isNone })
        }
        if ("clipsContent" in o) n = n.copy(clip = o.b("clipsContent") == true, overflow = when (o.s("overflowDirection")) { "VERTICAL" -> 1; "HORIZONTAL" -> 2; "BOTH" -> 3; else -> 0 })
        if ("constraints" in o) { val c = o["constraints"].obj(); n = n.copy(constraintH = max(0, sides.indexOf(c?.s("horizontal"))), constraintV = max(0, sides.indexOf(c?.s("vertical"))), lockAspect = o.b("constrainProportions") == true) }
        if ("pointCount" in o || "arcData" in o) {
            if (n.type == NodeType.ELLIPSE) o["arcData"].obj()?.let { a ->
                val k = 180f / kotlin.math.PI.toFloat(); var s = (a.f("startingAngle") ?: 0f) * k; var sweep = (a.f("endingAngle") ?: 6.2831855f) * k - s
                if (sweep < 0f) { s += sweep; sweep = -sweep }
                n = n.copy(arcStart = ((s % 360f) + 360f) % 360f, arcSweep = min(360f, sweep).let { if (it > 359.98f) 360f else it }, arcRatio = (a.f("innerRadius") ?: 0f).coerceIn(0f, 0.99f))
            } else if (n.type == NodeType.POLYGON || n.type == NodeType.STAR) n = n.copy(sides = (o.f("pointCount")?.toInt() ?: n.sides).coerceIn(3, 100), innerRatio = (o.f("innerRadius") ?: n.innerRatio).coerceIn(0.01f, 1f))
        }
        if ("reactions" in o) n = n.withInteractions(o["reactions"].arr().flatMap { reactionsOf(it.obj()) })
        if ("componentPropertyReferences" in o) {
            val r = o["componentPropertyReferences"].obj()
            fun id(k: String) = r?.s(k)?.substringAfterLast('#')
            n = n.copy(propVisible = id("visible"), propText = id("characters"), propSwap = id("mainComponent"))
        }
        if ("varMode" in o) n = n.copy(varMode = o.s("varMode"))
        return n
    }

    private fun withStrokes(n: Node, o: JsonObject): Node {
        val was = n.strokes
        val old = was.map { it.paint ?: Fill(it.color, it.visible, varId = it.varId) }
        val paints = paints(o["strokes"].arr(), old, n)
        val four = listOf("strokeTopWeight", "strokeRightWeight", "strokeBottomWeight", "strokeLeftWeight").map { o.f(it) }
        val w = o.f("strokeWeight") ?: four.filterNotNull().maxOrNull() ?: 1f
        val each = four.filterNotNull().takeIf { it.size == 4 && it.any { v -> v != it[0] } }
        val even = four[0].takeIf { four.all { v -> v != null && v == four[0] } } ?: w
        val width = each?.max() ?: even
        val dash = o["dashPattern"].arr().mapNotNull { it.num() }
        val cap = o.s("strokeCap").orEmpty(); val line = n.type == NodeType.LINE || n.type == NodeType.PATH
        val arrow = line && ("ARROW" in cap || cap == "TRIANGLE_FILLED")
        return n.copy(
            strokes = if (width <= 0f) emptyList() else paints.map { p ->
                StrokeStyle(
                    color = if (p.type == FillType.SOLID) p.color else p.stops.firstOrNull()?.color ?: p.color, width = width, visible = p.visible, varId = p.varId, paint = if (p.type == FillType.SOLID) null else p,
                    align = if (n.type == NodeType.LINE) 0 else when (o.s("strokeAlign")) { "INSIDE" -> 1; "OUTSIDE" -> 2; else -> 0 }, dash = dash.getOrElse(0) { 0f }, gap = dash.getOrElse(1) { dash.getOrElse(0) { 0f } },
                    join = when (o.s("strokeJoin")) { "ROUND" -> 1; "BEVEL" -> 2; else -> 0 }, cap = when (cap) { "ROUND" -> 1; "SQUARE" -> 2; else -> 0 }, sides = each.orEmpty(),
                )
            },
            arrowEnd = if (line) arrow else n.arrowEnd, arrowStart = if (line && !arrow) false else n.arrowStart,
        )
    }

    private fun layout(o: JsonObject, was: AutoLayout?): AutoLayout? {
        val mode = o.s("layoutMode")
        if (mode != "HORIZONTAL" && mode != "VERTICAL") return null
        val row = mode == "HORIZONTAL"
        fun at(k: String) = when (o.s(k)) { "CENTER" -> LayoutAlign.CENTER; "MAX", "BASELINE" -> LayoutAlign.END; else -> LayoutAlign.START }
        val along = o.s("primaryAxisSizingMode") != "FIXED"; val across = o.s("counterAxisSizingMode") != "FIXED"
        val l = o.f("paddingLeft") ?: 0f; val r = o.f("paddingRight") ?: 0f; val t = o.f("paddingTop") ?: 0f; val b = o.f("paddingBottom") ?: 0f
        val wrap = row && o.s("layoutWrap") == "WRAP"
        return (was ?: AutoLayout()).copy(
            direction = if (row) LayoutDirection.HORIZONTAL else LayoutDirection.VERTICAL, gap = o.f("itemSpacing") ?: 0f, paddingH = l, paddingV = t, paddingR = r.takeIf { it != l }, paddingB = b.takeIf { it != t },
            align = at("counterAxisAlignItems"), justify = at("primaryAxisAlignItems"), spaceBetween = o.s("primaryAxisAlignItems") == "SPACE_BETWEEN",
            hug = along && across, hugW = if (row) along else across, hugH = if (row) across else along, wrap = wrap, crossGap = if (wrap) o.f("counterAxisSpacing") else null,
        )
    }

    // ---------------------------------------------------------------- prototype

    private fun Say.reactions(n: Node) = list("reactions") {
        for (r0 in n.allInteractions) {
            val r = r0.canonical()
            val event = when (r.trigger) {
                ProtoTrigger.TAP -> "ON_CLICK"; ProtoTrigger.LONG_PRESS, ProtoTrigger.PRESS -> "ON_PRESS"; ProtoTrigger.DRAG -> "ON_DRAG"; ProtoTrigger.HOVER -> "ON_HOVER"; ProtoTrigger.MOUSE_ENTER -> "MOUSE_ENTER"; ProtoTrigger.MOUSE_LEAVE -> "MOUSE_LEAVE"
                ProtoTrigger.TOUCH_DOWN -> "MOUSE_DOWN"; ProtoTrigger.TOUCH_UP -> "MOUSE_UP"; ProtoTrigger.AFTER_DELAY -> "AFTER_TIMEOUT"; ProtoTrigger.VIDEO_END -> "ON_MEDIA_END"; ProtoTrigger.MOTION_END -> "MOTION_END"; ProtoTrigger.KEY -> "ON_KEY_DOWN"
            }
            fun Say.action() {
                fun Say.node(nav: String) { put("type", "NODE"); put("destinationId", r.target); put("navigation", nav) }
                when (r.action) {
                    ProtoAction.NAVIGATE -> node("NAVIGATE"); ProtoAction.OPEN_OVERLAY -> node("OVERLAY"); ProtoAction.SWAP_OVERLAY -> node("SWAP"); ProtoAction.SCROLL_TO -> node("SCROLL_TO"); ProtoAction.CHANGE_TO -> node("CHANGE_TO")
                    ProtoAction.BACK -> put("type", "BACK"); ProtoAction.CLOSE_OVERLAY -> put("type", "CLOSE"); ProtoAction.OPEN_URL -> { put("type", "URL"); put("url", r.url) }
                    else -> put("type", "UPDATE_MEDIA_RUNTIME")
                }
                if (r.anim == ProtoAnim.INSTANT) put("transition", null) else obj("transition") {
                    val side = when (r.dir) { ProtoDir.LEFT -> "LEFT"; ProtoDir.RIGHT -> "RIGHT"; ProtoDir.UP -> "TOP"; ProtoDir.DOWN -> "BOTTOM" }
                    put("type", when (r.anim) { ProtoAnim.DISSOLVE, ProtoAnim.SCALE -> "DISSOLVE"; ProtoAnim.SMART -> "SMART_ANIMATE"; ProtoAnim.PUSH -> "PUSH"; ProtoAnim.MOVE_IN -> "MOVE_IN"; ProtoAnim.MOVE_OUT -> "MOVE_OUT"; ProtoAnim.SLIDE_OUT -> "SLIDE_OUT"; else -> "SLIDE_IN" })
                    if (r.anim !in setOf(ProtoAnim.DISSOLVE, ProtoAnim.SCALE, ProtoAnim.SMART)) { put("direction", side); put("matchLayers", r.smartMatch) }
                    put("duration", r.duration / 1000f)
                    obj("easing") {
                        put("type", when (r.easing) { ProtoEasing.EASE_IN_OUT -> "EASE_IN_AND_OUT"; ProtoEasing.EASE_IN_OUT_BACK -> "EASE_IN_AND_OUT_BACK"; ProtoEasing.CUSTOM_BEZIER -> "CUSTOM_CUBIC_BEZIER"; else -> r.easing.name })
                        if (r.bezier.size == 4) obj("easingFunctionCubicBezier") { put("x1", r.bezier[0]); put("y1", r.bezier[1]); put("x2", r.bezier[2]); put("y2", r.bezier[3]) }
                        if (r.spring.size == 3) obj("easingFunctionSpring") { put("mass", r.spring[2]); put("stiffness", r.spring[0]); put("damping", r.spring[1]); put("initialVelocity", 0) }
                    }
                }
            }
            obj {
                obj("action") { action() }; list("actions") { obj { action() } }
                obj("trigger") { put("type", event); if (r.trigger == ProtoTrigger.AFTER_DELAY) put("timeout", r.delay / 1000f); if (r.trigger == ProtoTrigger.KEY) { put("device", "KEYBOARD"); list("keyCodes") {} } }
            }
        }
    }

    private fun reactionsOf(o: JsonObject?): List<Reaction> {
        val t = o?.get("trigger").obj() ?: return emptyList()
        val trigger = when (t.s("type")) {
            "ON_CLICK" -> ProtoTrigger.TAP; "ON_PRESS" -> ProtoTrigger.PRESS; "ON_DRAG" -> ProtoTrigger.DRAG; "ON_HOVER" -> ProtoTrigger.HOVER; "MOUSE_ENTER" -> ProtoTrigger.MOUSE_ENTER; "MOUSE_LEAVE" -> ProtoTrigger.MOUSE_LEAVE
            "MOUSE_DOWN" -> ProtoTrigger.TOUCH_DOWN; "MOUSE_UP" -> ProtoTrigger.TOUCH_UP; "AFTER_TIMEOUT" -> ProtoTrigger.AFTER_DELAY; "ON_MEDIA_END" -> ProtoTrigger.VIDEO_END; "MOTION_END" -> ProtoTrigger.MOTION_END; else -> return emptyList()
        }
        val list = o!!["actions"].arr().ifEmpty { listOfNotNull(o["action"]) }
        return list.mapNotNull { it.obj() }.mapNotNull { a ->
            val action = when (a.s("type")) {
                "BACK" -> ProtoAction.BACK; "CLOSE" -> ProtoAction.CLOSE_OVERLAY; "URL" -> ProtoAction.OPEN_URL
                "NODE" -> when (a.s("navigation")) { "OVERLAY" -> ProtoAction.OPEN_OVERLAY; "SWAP" -> ProtoAction.SWAP_OVERLAY; "SCROLL_TO" -> ProtoAction.SCROLL_TO; "CHANGE_TO" -> ProtoAction.CHANGE_TO; else -> ProtoAction.NAVIGATE }
                else -> return@mapNotNull null
            }
            val m = a["transition"].obj(); val e = m?.get("easing").obj()
            val curve = e?.get("easingFunctionCubicBezier").obj(); val spring = e?.get("easingFunctionSpring").obj()
            Reaction(
                trigger, action, a.s("destinationId"), a.s("url").orEmpty(),
                anim = when (m?.s("type")) { null -> ProtoAnim.INSTANT; "DISSOLVE" -> ProtoAnim.DISSOLVE; "SMART_ANIMATE" -> ProtoAnim.SMART; "PUSH" -> ProtoAnim.PUSH; "MOVE_IN" -> ProtoAnim.MOVE_IN; "MOVE_OUT" -> ProtoAnim.MOVE_OUT; "SLIDE_OUT" -> ProtoAnim.SLIDE_OUT; "SLIDE_IN" -> ProtoAnim.SLIDE_IN; else -> ProtoAnim.DISSOLVE },
                duration = (((m?.f("duration") ?: 0.3f)) * 1000f).roundToInt().coerceIn(0, 10000), dir = when (m?.s("direction")) { "RIGHT" -> ProtoDir.RIGHT; "TOP" -> ProtoDir.UP; "BOTTOM" -> ProtoDir.DOWN; else -> ProtoDir.LEFT },
                easing = when (val k = e?.s("type")) { "EASE_IN_AND_OUT" -> ProtoEasing.EASE_IN_OUT; "EASE_IN_AND_OUT_BACK" -> ProtoEasing.EASE_IN_OUT_BACK; "CUSTOM_CUBIC_BEZIER" -> ProtoEasing.CUSTOM_BEZIER; else -> ProtoEasing.entries.firstOrNull { it.name == k } ?: ProtoEasing.EASE_OUT },
                bezier = curve?.let { listOf(it.f("x1") ?: 0f, it.f("y1") ?: 0f, it.f("x2") ?: 1f, it.f("y2") ?: 1f) }.orEmpty(), spring = spring?.let { listOf(it.f("stiffness") ?: 100f, it.f("damping") ?: 10f, it.f("mass") ?: 1f) }.orEmpty(),
                delay = ((t.f("timeout") ?: 0.8f) * 1000f).roundToInt(), smartMatch = m?.b("matchLayers") == true,
            )
        }
    }
}

/** An outline as Figma's `vectorPaths` have it. */
internal fun List<Seg>.words(): String = buildString {
    for (s in this@words) {
        if (isNotEmpty()) append(' ')
        append(when (s.k) { 0 -> 'M'; 1 -> 'L'; 2 -> 'Q'; 3 -> 'C'; else -> 'Z' })
        for (v in s.p) { append(' '); val t = tidy(v.toDouble()); if (t == t.toLong().toFloat()) append(t.toLong()) else append(t) }
    }
}

/** Without the lines that lead back to where a closed outline began: closing it says the same. */
internal fun List<Seg>.trimmed(): List<Seg> {
    val out = ArrayList<Seg>(size); var sx = 0f; var sy = 0f
    for (s in this) {
        if (s.k == 0) { sx = s.p[0]; sy = s.p[1] }
        if (s.k == 4 && out.size > 1) out.last().let { l -> if (l.k == 1 && abs(l.p[0] - sx) < 0.001f && abs(l.p[1] - sy) < 0.001f && out[out.size - 2].k != 0) out.removeAt(out.size - 1) }
        out += s
    }
    return out
}

/** What a stretch of path points looks like as lines and curves. */
internal fun Node.drawn(): List<Seg> {
    if (segs.isNotEmpty()) return segs.trimmed()
    if (points.isEmpty()) return emptyList()
    val out = ArrayList<Seg>()
    out += Seg(0, listOf(points[0].x, points[0].y))
    fun to(a: Pt, b: Pt) { out += if (a.ox == 0f && a.oy == 0f && b.ix == 0f && b.iy == 0f) Seg(1, listOf(b.x, b.y)) else Seg(3, listOf(a.x + a.ox, a.y + a.oy, b.x + b.ix, b.y + b.iy, b.x, b.y)) }
    for (i in 0 until points.size - 1) to(points[i], points[i + 1])
    if (closed && points.size > 1) { to(points.last(), points[0]); out += Seg(4) }
    return out
}

internal val Node.isStraight: Boolean get() = straight()
