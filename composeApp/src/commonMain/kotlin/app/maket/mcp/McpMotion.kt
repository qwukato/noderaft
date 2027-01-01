// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.mcp

import app.maket.editor.EditorState
import app.maket.model.ClipBy
import app.maket.model.ClipOrder
import app.maket.model.ClipPhase
import app.maket.model.Ease
import app.maket.model.Key
import app.maket.model.MotionClip
import app.maket.model.MotionLoop
import app.maket.model.MotionStart
import app.maket.model.Node
import app.maket.model.ProtoEasing
import app.maket.model.Timeline
import app.maket.model.Track
import app.maket.model.Val
import app.maket.model.descendantIds
import app.maket.model.ownsTime
import app.maket.model.timeOf
import app.maket.motion.Looks
import app.maket.motion.MProps
import app.maket.motion.tracks
import app.maket.motion.withClips
import app.maket.motion.withTracks
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Motion for an AI: the timeline of a frame in plain words, and changes to it. Times are in milliseconds. */
internal object McpMotion {
    const val SEE = "How a layer, and everything in it, moves: timelines, keys (by property) and ready-made animations. Times are in ms."

    val CHANGE: String get() = "Animates a layer on the timeline of the frame it is in. `timeline` is for the frame itself: {length, loop: once|loop|pingpong, start: screen|tap|action}. " +
        "`animations` are ready-made ones: [{look, phase: in|loop|out, start, length, ease, from: below|above|left|right, by: layer|letter|word|line|child, order: forward|backward|center|random, overlap 0..1, amount, times}]; looks for in and out: ${names(ClipPhase.IN)}; for loop: ${names(ClipPhase.LOOP)}. " +
        "`keys` by property: {\"move\": [{t, value, ease}]}. move [dx,dy], x, y, scale [x,y] and rotate (degrees) are counted from the design (0,0 / 1,1 / 0 = as designed); others are values: opacity 0..1, size [w,h], radius, tilt [x,y], trim [start,end] 0..1, visible 0|1, font [size,spacing,line], \"fill/0\" and \"stroke/0\" a colour \"#RRGGBB\", \"effect/0\", text a string (numbers in it are counted). " +
        "Animate position, scale and rotation with move, scale and rotate, never with the design's own x and y. ease: linear, ease_in, ease_out, ease_in_out, ease_in_back, ease_out_back, ease_in_out_back, gentle, quick, bouncy, slow, hold, or [x1,y1,x2,y2]. " +
        "What is given takes the place of what there was of the same kind; an empty list takes it away. Look at moments with get_screenshot and its `time`."

    private fun names(p: ClipPhase) = Looks.all.filter { p in it.phases }.joinToString(", ") { it.id }

    // ---------------------------------------------------------------- in words

    private fun Val.say(): JsonElement = when { s != null -> JsonPrimitive(s); c.size == 1 && v.all { it == 1f } -> JsonPrimitive(hex(c[0])); c.isNotEmpty() -> buildJsonObject { putJsonArray("v") { v.forEach { add(it) } }; putJsonArray("c") { c.forEach { add(hex(it)) } } }; v.size == 1 -> JsonPrimitive(v[0]); else -> buildJsonArray { v.forEach { add(it) } } }
    private fun hex(c: Long) = "#" + (c and 0xFFFFFF).toString(16).padStart(6, '0').uppercase() + (if (c ushr 24 and 255 != 255L) (c ushr 24 and 255).toString(16).padStart(2, '0').uppercase() else "")
    private fun Ease.say(): JsonElement = if (hold) JsonPrimitive("hold") else if (kind == ProtoEasing.CUSTOM_BEZIER) buildJsonArray { bezier.forEach { add(it) } } else JsonPrimitive(kind.name.lowercase())
    private val SIDES = listOf("below", "above", "left", "right")

    fun look(s: EditorState, id: String): JsonObject? {
        val list = s.page.nodes; val n = list.firstOrNull { it.id == id } ?: return null
        val map = list.associateBy { it.id }; val ids = list.descendantIds(id) + id
        return buildJsonObject {
            put("id", n.id); put("name", n.name); put("onTimelineOf", map.timeOf(id) ?: id)
            putJsonArray("timelines") { for (f in list) if (f.id in ids && f.ownsTime()) { val l = f.timeline ?: Timeline(); addJsonObject { put("id", f.id); put("name", f.name); put("length", l.length); put("loop", l.loop.name.lowercase()); put("start", l.start.name.lowercase()); if (l.sounds.isNotEmpty()) putJsonArray("sounds") { l.sounds.forEach { addJsonObject { put("name", it.name); put("start", it.at); put("length", it.lasts) } } } } } }
            putJsonArray("layers") {
                for (m in list) if (m.id in ids && (m.tracks.isNotEmpty() || m.motion?.clips?.isNotEmpty() == true)) addJsonObject {
                    put("id", m.id); put("name", m.name)
                    if (m.tracks.isNotEmpty()) putJsonObject("keys") { for (t in m.tracks) putJsonArray(t.prop) { t.keys.forEach { k -> addJsonObject { put("t", k.t); put("value", k.at.say()); put("ease", k.ease.say()) } } } }
                    m.motion?.clips?.takeIf { it.isNotEmpty() }?.let { cs -> putJsonArray("animations") { cs.forEach { c -> addJsonObject { put("look", c.look); put("phase", c.phase.name.lowercase()); put("start", c.start); put("length", c.length); put("ease", c.ease.say()); if (Looks.of(c.look)?.sided == true) put("from", SIDES[c.dir and 3]); put("by", c.by.name.lowercase()); if (c.by != ClipBy.LAYER) { put("order", c.order.name.lowercase()); put("overlap", c.overlap) }; if (c.amount != 1f) put("amount", c.amount); if (c.phase == ClipPhase.LOOP) put("times", c.times) } } } }
                }
            }
        }
    }

    // ---------------------------------------------------------------- and back

    class Wrong(text: String) : Exception(text)

    private fun JsonElement?.num(): Float? = (this as? JsonPrimitive)?.let { it.floatOrNull ?: it.booleanOrNull?.let { b -> if (b) 1f else 0f } }
    private fun JsonElement?.word(): String? = (this as? JsonPrimitive)?.contentOrNull
    private inline fun <reified T : Enum<T>> JsonElement?.one(what: String, all: List<T>): T? = word()?.let { w -> all.firstOrNull { it.name.equals(w, true) } ?: throw Wrong("$what: no “$w”; there are ${all.joinToString(", ") { it.name.lowercase() }}") }

    private fun ease(e: JsonElement?, usual: Ease): Ease = when {
        e == null -> usual
        e is JsonArray -> e.mapNotNull { it.num() }.let { if (it.size != 4) throw Wrong("ease: a curve has four numbers"); Ease(ProtoEasing.CUSTOM_BEZIER, it) }
        e.word() == "hold" -> Ease(hold = true)
        else -> Ease(e.one("ease", ProtoEasing.entries.filter { it != ProtoEasing.CUSTOM_BEZIER && it != ProtoEasing.CUSTOM_SPRING })!!)
    }

    private fun color(t: String): Long { val h = t.removePrefix("#"); val x = h.toLongOrNull(16) ?: throw Wrong("“$t” is not a colour: #RRGGBB"); return when (h.length) { 6 -> x or 0xFF000000; 8 -> (x ushr 8) or ((x and 255) shl 24); 3 -> h.map { "$it$it" }.joinToString("").toLong(16) or 0xFF000000; else -> throw Wrong("“$t” is not a colour: #RRGGBB") } }

    /** [e] as a value like [was]. */
    private fun value(prop: String, e: JsonElement?, was: Val): Val {
        fun fit(l: List<Float>): List<Float> { if (l.isEmpty()) throw Wrong("$prop: a number is needed"); return if (was.v.size == 2 && l.size == 1) listOf(l[0], l[0]) else was.v.mapIndexed { i, x -> l.getOrNull(i) ?: x } }
        if (was.s != null) return Val(s = e.word() ?: throw Wrong("$prop: a string is needed"))
        return when {
            e is JsonArray -> was.copy(v = fit(e.map { it.num() ?: throw Wrong("$prop: numbers are needed") }))
            e is JsonObject -> was.copy(v = (e["v"] as? JsonArray)?.map { it.num() ?: 0f }?.let(::fit) ?: was.v, c = (e["c"] as? JsonArray)?.map { color(it.word().orEmpty()) }?.takeIf { it.size == was.c.size } ?: was.c)
            e.word()?.startsWith("#") == true && was.c.isNotEmpty() -> was.copy(c = was.c.mapIndexed { i, x -> if (i == 0) color(e.word()!!) else x })
            e.num() != null -> was.copy(v = fit(listOf(e.num()!!)))
            else -> throw Wrong("$prop: this is not a value for it")
        }
    }

    /** Does what [a] asks, as one step back for the person. Says how long the timeline is now. */
    fun change(s: EditorState, a: JsonObject): String = s.atRest {
        val list = s.page.nodes; val map = list.associateBy { it.id }
        val id = a["id"].word() ?: throw Wrong("An id is needed"); val n = map[id] ?: throw Wrong("There is no layer $id on the current page")
        val owner = map.timeOf(id) ?: throw Wrong("“${n.name}” is not in a frame: only what is in a frame has a timeline")
        var m: Node = n
        (a["keys"] as? JsonObject)?.let { o ->
            val self = n.parentId == null
            for ((prop, l) in o) {
                val p = MProps.of(prop) ?: throw Wrong("There is no property “$prop”"); if (self && prop in MProps.moves) throw Wrong("A screen itself doesn't move: animate what is in it")
                val was = p.get(n) ?: throw Wrong("“${n.name}” has no $prop")
                val ks = (l as? JsonArray ?: throw Wrong("$prop: a list of keys is needed")).map { k -> val q = k as? JsonObject ?: throw Wrong("$prop: a key is {t, value, ease}"); Key((q["t"].num() ?: throw Wrong("$prop: a key needs its time t")).coerceIn(0f, 600_000f), value(prop, q["value"], was), ease(q["ease"], Ease())) }
                m = m.withTracks(m.tracks.filter { it.prop != prop } + (if (ks.isEmpty()) emptyList() else listOf(Track(prop, ks.sortedBy { it.t }.distinctBy { it.t }))))
            }
        }
        (a["animations"] as? JsonArray)?.let { l ->
            if (n.parentId == null && l.isNotEmpty()) throw Wrong("Ready-made animations are for layers inside a frame")
            m = m.withClips(l.map { e ->
                val o = e as? JsonObject ?: throw Wrong("An animation is {look, phase, start, length…}")
                val look = Looks.of(o["look"].word().orEmpty()) ?: throw Wrong("There is no look “${o["look"].word()}”")
                val phase = o["phase"].one("phase", ClipPhase.entries) ?: look.phases.first(); if (phase !in look.phases) throw Wrong("“${look.id}” is not for ${phase.name.lowercase()}")
                val c: MotionClip = look.clip(phase, (o["start"].num() ?: 0f).coerceAtLeast(0f), n)
                c.copy(
                    length = (o["length"].num() ?: c.length).coerceIn(50f, 600_000f), ease = ease(o["ease"], c.ease), dir = o["from"].word()?.let { w -> SIDES.indexOf(w).also { if (it < 0) throw Wrong("from: ${SIDES.joinToString(", ")}") } } ?: c.dir,
                    by = o["by"].one("by", ClipBy.entries) ?: c.by, order = o["order"].one("order", ClipOrder.entries) ?: c.order, overlap = (o["overlap"].num() ?: c.overlap).coerceIn(0f, 1f), amount = (o["amount"].num() ?: c.amount).coerceIn(0.05f, 4f), times = (o["times"].num()?.toInt() ?: c.times).coerceIn(1, 200),
                )
            })
        }
        val t = a["timeline"] as? JsonObject
        val end = (m.tracks.flatMap { x -> x.keys.map { it.t } } + m.motion?.clips.orEmpty().map { it.start + it.length }).maxOrNull() ?: 0f
        fun timed(f: Node): Node { val l = f.timeline ?: Timeline(); return f.copy(timeline = l.copy(length = (t?.get("length").num() ?: maxOf(l.length, end)).coerceIn(100f, 600_000f), loop = t?.get("loop").one("loop", MotionLoop.entries) ?: l.loop, start = t?.get("start").one("start", MotionStart.entries) ?: l.start)) }
        if (owner == id) m = timed(m)
        val now = list.map { if (it.id == id) m else if (it.id == owner) timed(it) else it }
        s.finishTextEditing(); s.commit(now)
        "Done. The timeline of “${map.getValue(owner).name}” is ${now.first { it.id == owner }.timeline!!.length.toInt()} ms long."
    }
}
