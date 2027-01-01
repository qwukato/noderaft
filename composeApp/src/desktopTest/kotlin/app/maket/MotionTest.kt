// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.model.*
import app.maket.motion.*
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Motion: what a page looks like at a moment, and what a change made there means for its keys and its design. */
class MotionTest {
    private fun key(t: Float, vararg v: Float) = Key(t, Val(v.toList()))

    private fun page(r: Random): List<Node> {
        fun motion() = NodeMotion(buildList {
            if (r.nextInt(3) > 0) add(Track("move", listOf(key(0f, 0f, 0f), key(700f, r.nextFloat() * 200 - 100, r.nextFloat() * 200 - 100), key(1500f, r.nextFloat() * 90, 30f))))
            if (r.nextInt(3) == 0) add(Track("x", listOf(key(200f, 0f), key(900f, 60f))))
            if (r.nextBoolean()) add(Track("rotate", listOf(key(0f, 0f), key(1000f, r.nextFloat() * 300 - 150))))
            if (r.nextBoolean()) add(Track("scale", listOf(key(0f, 1f, 1f), key(1000f, 0.5f + r.nextFloat(), 0.5f + r.nextFloat()))))
            if (r.nextInt(3) == 0) add(Track("size", listOf(key(0f, 60f, 50f), key(1000f, 90f, 40f))))
            if (r.nextInt(3) == 0) add(Track("opacity", listOf(key(0f, 1f), key(1000f, 0.3f))))
        }, if (r.nextInt(3) == 0) listOf(Looks.of("rise")!!.clip(ClipPhase.IN, 200f, null), Looks.of("swing")!!.clip(ClipPhase.LOOP, 900f, null)) else emptyList(), if (r.nextBoolean()) 0.5f else r.nextFloat(), r.nextFloat())
        val out = mutableListOf(Node("f", NodeType.FRAME, "Screen", null, 100f, 50f, 400f, 700f, fills = listOf(Fill(0xFFFFFFFF)), timeline = Timeline(own = listOf(Track("opacity", listOf(key(0f, 1f), key(500f, .5f)))))))
        val homes = mutableListOf("f")
        repeat(14) { i ->
            val parent = homes[r.nextInt(homes.size)]
            val frame = r.nextInt(3) == 0
            out += Node("n$i", if (frame) NodeType.FRAME else if (r.nextBoolean()) NodeType.RECT else NodeType.ELLIPSE, "n$i", parent, 120f + r.nextInt(300), 60f + r.nextInt(500), 30f + r.nextInt(120), 30f + r.nextInt(120),
                rotation = if (r.nextInt(3) == 0) r.nextInt(-170, 170).toFloat() else 0f, fills = listOf(Fill(0xFF6750A4)), strokes = listOf(StrokeStyle(0xFF000000, 2f)), motion = if (r.nextBoolean()) motion() else null, clip = false)
            if (frame) homes += "n$i"
        }
        // (parents before their layers, as on a page)
        out += Node("loose", NodeType.RECT, "loose", null, -300f, 0f, 50f, 50f, fills = listOf(Fill(0xFFFF0000)))
        return out
    }

    /** By its lower right corner, as the handles do it: the other corner stays where it is, however the layer is turned. */
    private fun Node.pulled(dx: Float, dy: Float): Node { val c = center() + rotateVector(androidx.compose.ui.geometry.Offset(dx / 2f, dy / 2f), rotation); return copy(x = c.x - (w + dx) / 2f, y = c.y - (h + dy) / 2f, w = w + dx, h = h + dy) }

    private fun near(what: String, a: Node, b: Node) {
        val turn = abs(((a.rotation - b.rotation) % 360f + 540f) % 360f - 180f)
        assertTrue(abs(a.x - b.x) < 0.15f && abs(a.y - b.y) < 0.15f && abs(a.w - b.w) < 0.05f && abs(a.h - b.h) < 0.05f && turn < 0.05f, "$what ${a.id}: ${a.x} ${a.y} ${a.w} ${a.h} ${a.rotation} ≠ ${b.x} ${b.y} ${b.w} ${b.h} ${b.rotation}")
        assertEquals(a.fills, b.fills, what); assertEquals(a.opacity, b.opacity, 0.001f, what); assertEquals(a.strokes, b.strokes, what); assertEquals(a.cornerRadius, b.cornerRadius, 0.01f, what)
    }

    @Test fun whatIsSetIsSeen() {
        repeat(1200) { seed ->
            val r = Random(seed); val base = page(r); val t = r.nextInt(0, 1900).toFloat()
            val shown = MotionScene(base).at("f", t)
            val list = shown.nodes; val id = "n${r.nextInt(14)}"; val record = r.nextBoolean(); val op = r.nextInt(8)
            val edited = when (op) {
                0, 1 -> list.translateSubtrees(listOf(id), r.nextInt(-80, 80).toFloat(), r.nextInt(-80, 80).toFloat())
                2 -> { val n = list.first { it.id == id }; list.rotateSubtree(list.descendantIds(id) + id, n.center(), r.nextInt(-90, 90).toFloat()) }
                3 -> list.map { if (it.id == id) it.pulled(20f, 7f) else it }
                4 -> list.map { if (it.id == id) it.pulled(-9f, 15f) else it }
                5 -> list.map { if (it.id == id) it.copy(fills = listOf(Fill(0xFF00FF00, opacity = .4f)), opacity = .7f, cornerRadius = if (it.type == NodeType.ELLIPSE) 0f else 9f) else it }
                6 -> list.map { if (it.id == "f") it.copy(opacity = .8f) else it }
                else -> list.map { if (it.id == "loose") it.copy(x = it.x + 5f) else if (it.id == id) it.copy(strokes = listOf(it.strokes[0].copy(width = 5f))) else it }
            }
            val back = unposed(base, shown, edited, { it.clocks("f", t) }, record, Ease()) { MotionScene(it) }
            val again = MotionScene(back).at("f", t).nodes.byId()
            for (e in edited) near("seed $seed op $op record $record t $t", again.getValue(e.id), e)
            val ids = (if (op < 6 || op == 7) setOf(id) else setOf("f"))
            val kept = back.byId()
            for (b in base) {
                val k = kept.getValue(b.id)
                if (b.id !in ids && b.id != "loose" && (op >= 5 || b.id !in list.descendantIds(id))) assertTrue(k === b, "seed $seed op $op: ${b.id} wasn't touched")
                // Nothing of the design changes while keys are made
                if (record && b.id != "loose" && b.parentId != null) near("design, seed $seed op $op", k, b)
            }
            // Before the first key and after the last nothing else has changed
            if (!record) Unit
        }
    }

    @Test fun nothingSetNothingChanged() = repeat(200) { seed ->
        val base = page(Random(seed)); val shown = MotionScene(base).at("f", 640f)
        assertTrue(unposed(base, shown, shown.nodes, { it.clocks("f", 640f) }, true, Ease()) { MotionScene(it) } === base)
        assertEquals(base, unposed(base, shown, shown.nodes.map { it.copy() }, { it.clocks("f", 640f) }, true, Ease()) { MotionScene(it) })
    }

    private val grouped = listOf(
        Node("f", NodeType.FRAME, "Screen", null, 0f, 0f, 400f, 700f, fills = listOf(Fill(0xFFFFFFFF))),
        Node("g", NodeType.GROUP, "Group", "f", 40f, 40f, 200f, 100f),
        Node("a", NodeType.RECT, "a", "g", 40f, 40f, 80f, 100f), Node("b", NodeType.RECT, "b", "g", 160f, 60f, 80f, 40f),
        Node("row", NodeType.FRAME, "Row", "f", 40f, 300f, 220f, 60f, layout = AutoLayout(direction = LayoutDirection.HORIZONTAL, gap = 10f, paddingH = 10f, paddingV = 10f)),
        Node("r1", NodeType.RECT, "r1", "row", 50f, 310f, 40f, 40f), Node("r2", NodeType.RECT, "r2", "row", 100f, 310f, 40f, 40f),
    ).normalized()

    private fun change(base: List<Node>, t: Float, picked: Set<String>, record: Boolean = true, f: (List<Node>) -> List<Node>): List<Node> {
        val shown = MotionScene(base).at("f", t)
        return unposed(base, shown, f(shown.nodes), { it.clocks("f", t) }, record, Ease(), picked) { MotionScene(it) }
    }

    private fun tracksOf(l: List<Node>) = l.filter { it.tracks.isNotEmpty() }.associate { n -> n.id to n.tracks.map { it.prop } }

    @Test fun groupsGoAsOne() {
        val moved = change(grouped, 500f, setOf("g")) { it.translateSubtrees(listOf("g"), 30f, 20f).normalizeGroups() }
        assertEquals(mapOf("g" to listOf("move")), tracksOf(moved))
        assertEquals(listOf(30f, 20f), moved.first { it.id == "g" }.track("move")!!.keys.last().at.v)
        assertEquals(0f, moved.first { it.id == "g" }.track("move")!!.keys.first().t)
        // Turned the way the handle does it: every layer of the group by itself
        fun turned(l: List<Node>, deg: Float): List<Node> { val c = unionBounds(l.filter { it.parentId == "g" })!!.center; return l.map { n -> if (n.parentId != "g") n else { val q = rotatePoint(n.center(), c, deg); n.copy(x = q.x - n.w / 2f, y = q.y - n.h / 2f, rotation = normalizeAngle(n.rotation + deg)) } }.normalizeGroups() }
        val spun = change(moved, 1000f, setOf("g")) { turned(it, 40f) }
        assertEquals(mapOf("g" to listOf("move", "rotate")), tracksOf(spun))
        assertEquals(40f, spun.first { it.id == "g" }.track("rotate")!!.keys.last().at.v[0], 0.01f)
        // Made larger by a corner
        val larger = change(grouped, 800f, setOf("g")) { l -> val b = unionBounds(l.filter { it.parentId == "g" })!!; l.scaleKeepingFixed(setOf("g", "a", "b"), b, androidx.compose.ui.geometry.Rect(b.left, b.top, b.left + b.width * 1.5f, b.top + b.height * 1.5f)).normalizeGroups() }
        assertEquals(mapOf("g" to listOf("scale", "move")), tracksOf(larger))
        val seen = MotionScene(larger).at("f", 800f).nodes.byId(); val a = seen.toView(seen.getValue("a"), seen.getValue("a").center())
        assertEquals(40f + 60f, a.x, 0.1f); assertEquals(40f + 75f, a.y, 0.1f)
        // One layer of it: the group itself does nothing
        assertEquals(mapOf("a" to listOf("move")), tracksOf(change(grouped, 500f, setOf("a")) { it.translateSubtrees(listOf("a"), 30f, 20f).normalizeGroups() }))
        // Without recording the design changes, and nothing else
        val plain = change(grouped, 500f, setOf("g"), record = false) { it.translateSubtrees(listOf("g"), 30f, 20f).normalizeGroups() }
        assertTrue(tracksOf(plain).isEmpty()); assertEquals(70f, plain.first { it.id == "a" }.x)
    }

    @Test fun rowsStay() {
        val one = change(grouped, 500f, setOf("r1")) { it.translateSubtrees(listOf("r1"), 0f, -30f) }
        assertEquals(mapOf("r1" to listOf("move")), tracksOf(one))
        // A wider one pushes the next, which gets no keys of its own
        val wide = change(grouped, 500f, setOf("r1")) { l -> l.map { if (it.id == "r1") it.copy(w = 80f) else it }.normalized() }
        assertEquals(mapOf("r1" to listOf("size")), tracksOf(wide))
        assertEquals(140f, MotionScene(wide).at("f", 500f).nodes.first { it.id == "r2" }.x, 0.01f)
    }

    @Test fun inAndOut() {
        fun clip(id: String, phase: ClipPhase, start: Float) = MotionClip(id, "fade", phase, start, 500f, Ease(ProtoEasing.LINEAR))
        val n = Node("x", NodeType.RECT, "x", "f", 0f, 0f, 10f, 10f, motion = NodeMotion(clips = listOf(clip("1", ClipPhase.IN, 200f), clip("2", ClipPhase.OUT, 1000f), clip("3", ClipPhase.IN, 2000f))))
        val s = MotionScene(grouped + n)
        fun seen(t: Float) = s.at("f", t).nodes.last().pose?.alpha ?: 1f
        assertEquals(listOf(0f, 0f, .5f, 1f, 1f, .5f, 0f, 0f, .5f, 1f), listOf(0f, 200f, 450f, 700f, 1000f, 1250f, 1500f, 1900f, 2250f, 2600f).map { seen(it) })
    }

    @Test fun numbersCount() {
        fun at(a: String, b: String, p: Float) = Track("text", listOf(Key(0f, Val(s = a), Ease()), Key(1000f, Val(s = b), Ease(ProtoEasing.LINEAR)))).at(p * 1000f)!!.s
        assertEquals("50", at("0", "100", .5f)); assertEquals("6 250 ₽", at("0 ₽", "12 500 ₽", .5f)); assertEquals("1,5", at("1,0", "2,0", .5f)); assertEquals("-5%", at("0%", "-10%", .5f))
        assertEquals("Раз", at("Раз", "Два", .9f)); assertEquals("Два", at("Раз", "Два", 1f)); assertEquals("Шаг 2 из 5", at("Шаг 2 из 5", "Шаг 3 из 5", .5f))
    }

    @Test fun isSaved() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = false }
        val l = page(Random(5)).map { it.copy(trim = Trim(.1f, .6f)) }
        assertEquals(l, json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Node.serializer()), json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Node.serializer()), l)))
    }
}
