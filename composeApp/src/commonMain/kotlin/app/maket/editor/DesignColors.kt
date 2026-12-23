// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.putNew
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.maket.model.Node

/**
 * Colours for new layers and for the Material 3 library, from the app's design scheme: the wallpaper
 * (Android) or the Windows accent when "dynamic colour" is on, lavender otherwise.
 */
object DesignColors {
    /** Fill of a freshly drawn shape: the accent, dark enough to stand out on light frames and the canvas. */
    var shapeFill by mutableStateOf(M3.primary)
        private set
    /** Baseline M3 role colour → the same role in the current light scheme (empty for the plain baseline). */
    var roles: Map<Long, Long> by mutableStateOf(emptyMap())
        private set
    /** Baseline M3 role colour → the same role in the current dark scheme (same accent, dark tones). */
    var darkRoles: Map<Long, Long> by mutableStateOf(M3Dark)
        private set

    private var appLight: ColorScheme? = null
    private var appDark: ColorScheme? = null
    /** The open file's colour source ("" = follow the app: wallpaper when dynamic colour is on). */
    private var docSource: String = ""
    private var docSeed: Long = M3.primary

    private fun fromScheme(s: ColorScheme): Map<Long, Long> {
        fun c(x: androidx.compose.ui.graphics.Color) = x.toArgbLong()
        return mapOf(
            M3.primary to c(s.primary), M3.onPrimary to c(s.onPrimary),
            M3.primaryContainer to c(s.primaryContainer), M3.onPrimaryContainer to c(s.onPrimaryContainer),
            M3.secondaryContainer to c(s.secondaryContainer), M3.onSecondaryContainer to c(s.onSecondaryContainer),
            M3.tertiaryContainer to c(s.tertiaryContainer), M3.onTertiaryContainer to c(s.onTertiaryContainer),
            M3.surface to c(s.surface), M3.surfaceLow to c(s.surfaceContainerLow), M3.surfaceContainer to c(s.surfaceContainer),
            M3.surfaceHigh to c(s.surfaceContainerHigh), M3.surfaceHighest to c(s.surfaceContainerHighest),
            M3.onSurface to c(s.onSurface), M3.onSurfaceVariant to c(s.onSurfaceVariant),
            M3.outline to c(s.outline), M3.outlineVariant to c(s.outlineVariant),
            M3.inverseSurface to c(s.inverseSurface), M3.inverseOnSurface to c(s.inverseOnSurface), M3.inversePrimary to c(s.inversePrimary),
            0xFF625B71 to c(s.secondary), 0xFF7D5260 to c(s.tertiary), 0xFFD0BCFF to c(s.inversePrimary),
            M3.error to c(s.error), 0xFFF9DEDC to c(s.errorContainer),
        )
    }

    /** The app's own schemes (wallpaper / accent when dynamic colour is on, lavender otherwise). */
    fun update(light: ColorScheme, dark: ColorScheme? = null, monetL: ColorScheme? = null, monetD: ColorScheme? = null) {
        appLight = light
        appDark = dark
        monetLight = monetL
        monetDark = monetD
        recompute()
    }
    private var monetLight: ColorScheme? = null
    private var monetDark: ColorScheme? = null

    /** The open file's choice (Document.colorScheme / colorSeed). */
    fun useDocument(source: String, seed: Long, values: Map<String, String> = emptyMap()) {
        docSource = source
        docSeed = seed
        docValues = values
        recompute()
    }
    private var docValues: Map<String, String> = emptyMap()
    /** Accents picked by hand in the open file: its components may still wear any of them. */
    var docSeeds: List<Long> = emptyList()

    /** The device accent (Monet primary; the app's primary where there is none) — ?android:attr/colorAccent. */
    fun systemAccent(dark: Boolean): Long =
        ((if (dark) monetDark else monetLight) ?: (if (dark) appDark else appLight))?.primary?.toArgbLong() ?: if (dark) 0xFFD0BCFF else M3.primary

    /** Every scheme the editor knows (for recolouring things made in any of them). */
    fun knownMaps(extraSeeds: List<Long>): List<Pair<Map<Long, Long>, Map<Long, Long>>> =
        (listOf("" to 0L, SCHEME_BASELINE to 0L, SCHEME_MONET to 0L) + SchemePresets.map { it.key to it.seed } + extraSeeds.map { SCHEME_CUSTOM to it })
            .distinct().map { (k, sd) -> mapsFor(k, sd) } + listOf(roles to darkRoles)

    /** A role value from colors.xml: hex, or an attribute resolved against [l] / [d] (the scheme before overrides). */
    fun resolve(v: String, dark: Boolean, base: Map<Long, Long>): Long? {
        val t = v.trim()
        if (t.startsWith("#")) {
            val h = t.substring(1)
            val n = h.toLongOrNull(16) ?: return null
            return when (h.length) { 6 -> 0xFF000000L or n; 8 -> n; else -> null }
        }
        if (t == "?android:attr/colorAccent" || t == "?android:attr/colorPrimary") return systemAccent(dark)
        val name = t.substringAfterLast('/')
        val def = RoleDefs.firstOrNull { it.name == name } ?: return null
        return base[def.base] ?: if (dark) M3Dark[def.base] else def.base
    }

    /** The light and dark role maps a source gives (what [useDocument] would set), without switching to it. */
    fun mapsFor(source: String, seed: Long): Pair<Map<Long, Long>, Map<Long, Long>> = when (source) {
        "" -> {
            val l = appLight?.let { fromScheme(it) }.orEmpty().filter { (k, v) -> k != v }
            val d = appDark?.let { fromScheme(it) } ?: if (l.isEmpty()) M3Dark else schemeRoles(SeedPalettes(l[M3.primary] ?: M3.primary), true)
            l to d
        }
        SCHEME_BASELINE -> emptyMap<Long, Long>() to M3Dark
        SCHEME_MONET -> {
            val l = monetLight?.let { fromScheme(it) }
            val d = monetDark?.let { fromScheme(it) }
            if (l != null) l.filter { (k, v) -> k != v } to (d ?: schemeRoles(SeedPalettes(l[M3.primary] ?: M3.primary), true))
            else emptyMap<Long, Long>() to M3Dark
        }
        else -> {
            val mono = source == "mono"
            val sd = SchemePresets.firstOrNull { it.key == source }?.seed ?: seed
            val p = SeedPalettes(sd, mono)
            schemeRoles(p, false) to schemeRoles(p, true)
        }
    }

    /** The maps a component's own palette ("_colors": a scheme's key or "custom:rrggbb") gives; the file's without one. */
    fun mapsOf(tag: String?): Pair<Map<Long, Long>, Map<Long, Long>> {
        if (tag.isNullOrEmpty()) return roles to darkRoles
        val seed = tag.removePrefix("$SCHEME_CUSTOM:").takeIf { it != tag }?.toLongOrNull(16)?.let { it or 0xFF000000L }
        return ownMaps.getOrPut(tag + "|" + (monetLight?.primary?.value ?: 0uL)) { if (seed != null) mapsFor(SCHEME_CUSTOM, seed) else mapsFor(tag, M3.primary) }
    }
    private val ownMaps = HashMap<String, Pair<Map<Long, Long>, Map<Long, Long>>>()

    private fun recompute() {
        val (l0, d0) = mapsFor(docSource, docSeed)
        // colors.xml / colors-night.xml on top of the scheme
        val l = HashMap(l0)
        val d = HashMap(d0)
        for (r in RoleDefs) {
            docValues[r.name]?.let { v -> resolve(v, false, l0)?.let { l[r.base] = it } }
            docValues[r.name + ".night"]?.let { v -> resolve(v, true, d0)?.let { d[r.base] = it } }
        }
        roles = l
        darkRoles = d
        shapeFill = l[M3.primary] ?: M3.primary
        // Variations flip colours with the same pairs (light role ↔ dark role)
        val pairs = HashMap<Long, Long>()
        for ((k, dv) in d) {
            val lv = l[k] ?: k
            pairs[lv] = dv
            pairs.putNew(dv, lv)
        }
        app.maket.model.ThemeFlip.pairs = pairs
    }
}

/**
 * Recolours [nodes] from one scheme to another: every colour that is a role of the old light / dark scheme becomes
 * the same role of the new one (alpha kept). Colours that aren't roles stay.
 */
fun recolourScheme(nodes: List<Node>, from: Pair<Map<Long, Long>, Map<Long, Long>>, to: Pair<Map<Long, Long>, Map<Long, Long>>): List<Node> {
    val m = HashMap<Long, Long>()
    val keys = M3Dark.keys
    for (k in keys) {
        val oldL = from.first[k] ?: k
        val newL = to.first[k] ?: k
        val oldD = from.second[k] ?: M3Dark[k] ?: continue
        val newD = to.second[k] ?: M3Dark[k] ?: continue
        if (oldL != newL) m.putNew(oldL, newL)
        if (oldD != newD) m.putNew(oldD, newD)
    }
    if (m.isEmpty()) return nodes
    fun c(x: Long): Long {
        val o = m[x or 0xFF000000L] ?: return x
        return (o and 0xFFFFFF) or (x and 0xFF000000L)
    }
    return nodes.map { n ->
        if (ownKit(n.libKey)) n
        else n.copy(
            fills = n.fills.map { f -> f.copy(color = c(f.color), stops = f.stops.map { s -> s.copy(color = c(s.color)) }) },
            strokes = n.strokes.map { s -> s.copy(color = c(s.color)) },
        )
    }
}

private fun Long.role(m: Map<Long, Long>): Long {
    // Keep the alpha the library gave it (state layers, scrims): match on the colour part only
    val a = this and 0xFF000000L
    val hit = m[(this and 0xFFFFFFL) or 0xFF000000L] ?: return this
    return (hit and 0xFFFFFFL) or a
}

/** Library pieces in the current scheme's colours, or in their own palette ([colors], see [DesignColors.mapsOf]). */
fun List<Node>.themed(colors: String? = null, maps: Pair<Map<Long, Long>, Map<Long, Long>> = DesignColors.mapsOf(colors)): List<Node> {
    val m = maps.first
    if (m.isEmpty()) return this
    // iOS components keep Apple's colours
    if (firstOrNull()?.let { ownKit(it.libKey) || it.libProps["kit"] == "ios" || it.libProps["kit"] == "oneui" } == true) return this
    return map { n ->
        n.copy(
            fills = n.fills.map { f -> f.copy(color = f.color.role(m), stops = f.stops.map { s -> s.copy(color = s.color.role(m)) }) },
            strokes = n.strokes.map { s -> s.copy(color = s.color.role(m)) },
        )
    }
}

/** Material 3 baseline dark scheme: each light role → the same role in dark (material-theme-builder baseline). */
val M3Dark: Map<Long, Long> = mapOf(
    M3.primary to 0xFFD0BCFF, M3.onPrimary to 0xFF381E72, M3.primaryContainer to 0xFF4F378B, M3.onPrimaryContainer to 0xFFEADDFF,
    0xFF625B71 to 0xFFCCC2DC, M3.secondaryContainer to 0xFF4A4458, M3.onSecondaryContainer to 0xFFE8DEF8,
    0xFF7D5260 to 0xFFEFB8C8, M3.tertiaryContainer to 0xFF633B48, M3.onTertiaryContainer to 0xFFFFD8E4,
    M3.surface to 0xFF141218, M3.surfaceLow to 0xFF1D1B20, M3.surfaceContainer to 0xFF211F26, M3.surfaceHigh to 0xFF2B2930, M3.surfaceHighest to 0xFF36343B,
    M3.onSurface to 0xFFE6E0E9, M3.onSurfaceVariant to 0xFFCAC4D0, M3.outline to 0xFF938F99, M3.outlineVariant to 0xFF49454F,
    M3.error to 0xFFF2B8B5, 0xFFF9DEDC to 0xFF8C1D18, M3.inverseSurface to 0xFFE6E0E9, M3.inverseOnSurface to 0xFF322F35, M3.inversePrimary to 0xFF6750A4,
)

/**
 * A Material component in its dark (or back in its light) appearance: every role colour swaps for the same role in
 * the other scheme, in one pass (so a colour is never mapped twice). Works on the baseline colours and on the ones
 * the current scheme (wallpaper / accent) gave them.
 */
fun List<Node>.m3Appearance(dark: Boolean, colors: String? = null, maps: Pair<Map<Long, Long>, Map<Long, Long>> = DesignColors.mapsOf(colors)): List<Node> {
    // The same accent in both: the file's own light and dark schemes (not the baseline lavender)
    val (roles, darks) = maps
    val m = HashMap<Long, Long>()
    for (k in M3Dark.keys) {
        val d = darks[k] ?: M3Dark.getValue(k)
        val l = roles[k] ?: k
        if (dark) { m.putNew(l, d); m.putNew(k, d) } else { m.putNew(d, l); m.putNew(M3Dark.getValue(k), l) }
    }
    fun c(x: Long): Long {
        val a = x and 0xFF000000L
        val o = m[x or 0xFF000000L] ?: return x
        return (o and 0xFFFFFF) or a
    }
    return map { n ->
        n.copy(
            fills = n.fills.map { f -> f.copy(color = c(f.color), stops = f.stops.map { s -> s.copy(color = c(s.color)) }) },
            strokes = n.strokes.map { s -> s.copy(color = c(s.color)) },
        )
    }
}
