// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * Variations: pages that share one layout. A variation page mirrors its main page layer by layer (each layer's
 * [Node.twin] is the main page's layer): where things are, what they are and how they nest is one and the same on
 * every page of the set, while each page keeps its own look — colours, strokes, corners, effects, opacity, blend and
 * variable mode. Moving, resizing, adding or deleting a layer on any page of the set does the same on all of them;
 * changing a colour or a corner changes it only where it was changed.
 */

/** What a variation may change on its own. Everything else about a layer is shared by the set. */
data class Look(
    val fills: List<Fill>,
    val strokes: List<StrokeStyle>,
    val effects: List<Effect>,
    val shadow: Shadow?,
    val cornerRadius: Float,
    val cornerRadii: List<Float>,
    val innerCorner: Float,
    val opacity: Float,
    val blend: LayerBlend,
    val varMode: String?,
    val exposure: Float,
    val contrast: Float,
    val saturation: Float,
    val temperature: Float,
    val cornerSmoothing: Float = 0f,
    val adjust: ImageAdjust? = null,
    val imageOpacity: Float = 1f,
)

fun Node.look() = Look(
    fills, strokes, effects, shadow, cornerRadius, cornerRadii, innerCorner, opacity, blend, varMode,
    exposure, contrast, saturation, temperature, cornerSmoothing, adjust, imageOpacity,
)

fun Node.withLook(l: Look): Node {
    if (look() == l) return this
    return copy(
        fills = l.fills, strokes = l.strokes, effects = l.effects, shadow = l.shadow,
        cornerRadius = l.cornerRadius, cornerRadii = l.cornerRadii, innerCorner = l.innerCorner,
        opacity = l.opacity, blend = l.blend, varMode = l.varMode,
        exposure = l.exposure, contrast = l.contrast, saturation = l.saturation, temperature = l.temperature,
        cornerSmoothing = l.cornerSmoothing, adjust = l.adjust, imageOpacity = l.imageOpacity,
    )
}

/**
 * A variation's look after the main page's look went from [old] to [new]: what the variation set for itself stays,
 * what it still had from the main page follows it (Figma-style overrides, property by property).
 */
fun mergeLook(mine: Look, old: Look?, new: Look): Look {
    if (old == null || old == new) return mine
    fun <T> pick(m: T, o: T, n: T): T = if (m == o) n else m
    return Look(
        pick(mine.fills, old.fills, new.fills), pick(mine.strokes, old.strokes, new.strokes),
        pick(mine.effects, old.effects, new.effects), pick(mine.shadow, old.shadow, new.shadow),
        pick(mine.cornerRadius, old.cornerRadius, new.cornerRadius), pick(mine.cornerRadii, old.cornerRadii, new.cornerRadii),
        pick(mine.innerCorner, old.innerCorner, new.innerCorner), pick(mine.opacity, old.opacity, new.opacity),
        pick(mine.blend, old.blend, new.blend), pick(mine.varMode, old.varMode, new.varMode),
        pick(mine.exposure, old.exposure, new.exposure), pick(mine.contrast, old.contrast, new.contrast),
        pick(mine.saturation, old.saturation, new.saturation), pick(mine.temperature, old.temperature, new.temperature),
        pick(mine.cornerSmoothing, old.cornerSmoothing, new.cornerSmoothing), pick(mine.adjust, old.adjust, new.adjust), pick(mine.imageOpacity, old.imageOpacity, new.imageOpacity),
    )
}

/** The main page of [page]'s set (itself when it is the main page); null when it has no variations. */
fun List<Page>.variationBase(page: Page): Page? {
    val base = page.variantOf?.let { id -> firstOrNull { it.id == id } } ?: page
    return base.takeIf { b -> b.id != page.id || any { it.variantOf == b.id } }
}

/** Every page of [page]'s set, the main page first; empty when it has none. */
fun List<Page>.variationSet(page: Page): List<Page> {
    val base = variationBase(page) ?: return emptyList()
    return listOf(base) + filter { it.variantOf == base.id }
}

private fun Reaction.retarget(map: Map<String, String>): Reaction = target?.let { map[it] }?.let { copy(target = it) } ?: this

fun Node.retargeted(map: Map<String, String>): Node {
    if (interactions.isEmpty() && reaction == null) return this
    return copy(
        interactions = if (interactions.isEmpty()) interactions else interactions.map { it.retarget(map) },
        reaction = reaction?.retarget(map),
    )
}

/**
 * A variation's layers after its main page changed: the main page's layers in its order and places, each with the
 * look it had on the variation (new layers come with the main page's look). Layers whose main layer is the same
 * object as in [oldBase] are kept as they are, so a drag on the main page touches only what moved.
 */
fun syncFromBase(base: List<Node>, oldBase: Map<String, Node>?, variant: List<Node>, flip: Boolean = false): List<Node> {
    val byTwin = HashMap<String, Node>(variant.size * 2)
    for (v in variant) v.twin?.let { byTwin.putNew(it, v) }
    val idOf = HashMap<String, String>(base.size * 2)
    for (b in base) idOf[b.id] = byTwin[b.id]?.id ?: newId()
    var same = base.size == variant.size
    val out = base.mapIndexed { i, b ->
        val v = byTwin[b.id]
        val n = if (v != null && oldBase != null && oldBase[b.id] === b) v
        else {
            val c = b.copy(
                id = idOf.getValue(b.id), twin = b.id,
                parentId = b.parentId?.let { idOf[it] ?: it },
                // The main page's components live there: here they are plain copies (no second library entry)
                isComponent = false, isComponentSet = false, componentProps = emptyList(),
            ).retargeted(idOf)
            // A layer new to this variation: in its theme (a dark variation's new frame comes dark too)
            if (v != null) c.withLook(mergeLook(v.look(), oldBase?.get(b.id)?.look(), b.look())) else if (flip) c.flippedTheme() else c
        }
        if (same && variant[i] !== n) same = false
        n
    }
    return if (same) variant else out
}

/**
 * The main page's layers after an edit on a variation: the variation's order and places, each layer with the main
 * page's own look (a layer added on the variation brings its look along). Returns the main page's layers and the
 * variation's layers with every new layer tied to its new twin. Layers of the main page the variation didn't know
 * about yet are kept.
 */
fun toBase(variant: List<Node>, oldVariant: Map<String, Node>, oldBase: List<Node>, flip: Boolean = false): Pair<List<Node>, List<Node>> {
    val baseById = oldBase.associateBy { it.id }
    val used = HashSet<String>()
    val known = HashSet<String>()
    oldVariant.values.forEach { v -> v.twin?.let { known += it } }
    val tied = variant.map { v ->
        val t = v.twin
        if (t != null && t in baseById && used.add(t)) v
        else v.copy(twin = newId().also { used += it })
    }
    val back = HashMap<String, String>(tied.size * 2)
    for (v in tied) back[v.id] = v.twin!!
    val out = ArrayList<Node>(tied.size + 4)
    for (v in tied) {
        val b0 = baseById[v.twin]
        out += if (b0 != null && oldVariant[v.id] === v) b0
        else v.copy(
            id = v.twin!!, twin = null,
            parentId = v.parentId?.let { back[it] ?: it },
            isComponent = b0?.isComponent ?: false,
            isComponentSet = b0?.isComponentSet ?: false,
            componentProps = b0?.componentProps ?: emptyList(),
        ).retargeted(back).let { c -> if (b0 != null) c.withLook(b0.look()) else if (flip) c.flippedTheme() else c }
    }
    // Layers the variation never had (added to the main page some other way): kept, inside what is still there
    val ids = out.mapTo(HashSet()) { it.id }
    for (b in oldBase) {
        if (b.id in ids || b.id in known) continue
        if (b.parentId == null || b.parentId in ids) { out += b; ids += b.id }
    }
    return out to tied
}

/**
 * Keeps the set of [edited] in step after its layers changed ([before]: the pages as they were). An edit on a
 * variation goes to the main page first; then every other variation follows the main page.
 */
fun List<Page>.withVariationsSynced(edited: String, before: List<Page>, modes: List<VarMode>, vars: List<ColorVar>): List<Page> {
    val e = firstOrNull { it.id == edited } ?: return this
    val baseId = e.variantOf?.takeIf { id -> any { it.id == id } } ?: e.id
    if (none { it.variantOf == baseId }) return this
    val oldBasePage = before.firstOrNull { it.id == baseId }
    val oldBase = oldBasePage?.nodes?.associateBy { it.id }
    val out = toMutableList()
    var base = out.first { it.id == baseId }.nodes
    if (e.id != baseId) {
        val oldV = before.firstOrNull { it.id == e.id }?.nodes?.associateBy { it.id } ?: emptyMap()
        val (nb, nv) = toBase(e.nodes, oldV, base, e.flipped)
        base = nb.withVariables(modes, vars)
        out.eachReplaced { p ->
            when (p.id) {
                baseId -> p.copy(nodes = base)
                e.id -> p.copy(nodes = nv)
                else -> p
            }
        }
    }
    out.eachReplaced { p ->
        if (p.variantOf != baseId || p.id == e.id) p
        else {
            val synced = syncFromBase(base, oldBase, p.nodes, p.flipped)
            if (synced === p.nodes) p else p.copy(nodes = synced.withVariables(modes, vars))
        }
    }
    return out
}

/** Which layer of [to]'s page is [id] of [from]'s (variations of one set). */
fun mirrorIds(ids: Collection<String>, from: List<Node>, to: List<Node>): Set<String> {
    val key = from.associate { it.id to (it.twin ?: it.id) }
    val back = HashMap<String, String>()
    for (n in to) back[n.twin ?: n.id] = n.id
    return ids.mapNotNull { key[it]?.let { k -> back[k] } }.toSet()
}

// ------------------------------------------------------------------ themes

/** Light role ↔ dark role of the file's colour scheme (set by the editor): these flip exactly, keeping the accent. */
object ThemeFlip {
    var pairs: Map<Long, Long> = emptyMap()
}

/** A colour for the other theme: greys swap light and dark; colours keep their hue and take a tone that reads there. */
fun flipTone(argb: Long): Long {
    ThemeFlip.pairs[argb or 0xFF000000L]?.let { return (it and 0xFFFFFF) or (argb and 0xFF000000L) }
    val a = (argb ushr 24) and 0xFF
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    // Chroma (not HSL saturation, which blows up near white): tinted greys stay greys
    val d = mx - mn
    var h = when {
        d == 0f -> 0f
        mx == r -> ((g - b) / d) % 6f
        mx == g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f
    if (h < 0f) h += 360f
    // Near-white ↔ the M3 dark surface rather than pure black (and back)
    // Colours: a deep accent turns light (M3 tone 40 → ~80), a light one turns deep
    val nl = if (d < 0.16f) 0.07f + (1f - l) * 0.86f else (if (l < 0.5f) 1f - l * 0.6f else 1f - l).coerceIn(0.18f, 0.86f)
    val c = min(d, 1f - abs(2f * nl - 1f))
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = nl - c / 2f
    val (r1, g1, b1) = when ((h / 60f).toInt().coerceIn(0, 5)) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255).toLong()
    return (a shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
}

private fun Fill.flipped(): Fill = if (varId != null || type == FillType.IMAGE) this
else copy(color = flipTone(color), stops = stops.map { it.copy(color = flipTone(it.color)) })

/** The layer in the other theme (colours bound to variables follow their mode and stay as they are). */
fun Node.flippedTheme(): Node = copy(
    fills = fills.map { it.flipped() },
    strokes = strokes.map { s -> if (s.varId != null) s else s.copy(color = flipTone(s.color), paint = s.paint?.flipped()) },
)

/** Roughly how light the page reads (0 dark … 1 light), from its screens' backgrounds. */
fun List<Node>.lightness(): Float {
    val solid = filter { it.parentId == null && it.visible }.mapNotNull { n -> n.fills.lastOrNull { it.visible && it.type == FillType.SOLID } }
    if (solid.isEmpty()) return 1f
    return solid.map { f ->
        val c = f.color
        (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f
    }.average().toFloat()
}

/**
 * The pages without [id]. When it was a main page, its first variation takes its place for the others (and gets
 * back the components the main page had).
 */
fun List<Page>.withoutPage(id: String): List<Page> {
    val gone = firstOrNull { it.id == id }
    val rest = filterNot { it.id == id }
    val heir = rest.firstOrNull { it.variantOf == id } ?: return rest
    val old = gone?.nodes?.associateBy { it.id } ?: emptyMap()
    val toHeir = heir.nodes.associate { (it.twin ?: it.id) to it.id }
    return rest.map { p ->
        when {
            p.id == heir.id -> p.copy(variantOf = null, nodes = p.nodes.map { n ->
                val b = n.twin?.let { old[it] }
                n.copy(twin = null, isComponent = b?.isComponent ?: n.isComponent, isComponentSet = b?.isComponentSet ?: n.isComponentSet, componentProps = b?.componentProps ?: n.componentProps)
            })
            p.variantOf == id -> p.copy(variantOf = heir.id, nodes = p.nodes.map { n -> n.copy(twin = n.twin?.let { toHeir[it] }) })
            else -> p
        }
    }
}

/** [id] as a page of its own: no longer follows its main page. */
fun List<Page>.unlinked(id: String): List<Page> = map { p ->
    if (p.id == id) p.copy(variantOf = null, nodes = p.nodes.map { if (it.twin == null) it else it.copy(twin = null) }) else p
}

/** Replaces every item with what [by] makes of it, in place. */
internal inline fun <T> MutableList<T>.eachReplaced(by: (T) -> T) { for (i in indices) this[i] = by(this[i]) }

/** Adds [value] unless the key has one already (java's putIfAbsent, which only Java has). */
internal fun <K, V> MutableMap<K, V>.putNew(key: K, value: V) { if (key !in this) this[key] = value }
