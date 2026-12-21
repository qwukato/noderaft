// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.maket.ui.components.TonalChip
import app.maket.ui.tr
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Colour schemes for the Material library, the way Android Studio's theme builder makes them: a seed colour gives
 * tonal palettes (primary, secondary, tertiary, neutral, neutral variant), and every M3 role takes a fixed tone of
 * one of them — in light and in dark. Tones are CIELAB L* (exactly M3's "tone"); hue and chroma are taken in LCh.
 */

/** One colour source for a file: the M3 baseline, the wallpaper (Monet), a preset accent or the user's own seed. */
data class SchemeSource(val key: String, val title: () -> String, val seed: Long)

/** The M3 baseline (lavender, tokens exactly as in material3). */
const val SCHEME_BASELINE = "baseline"
/** Android's wallpaper colours (Material You / Monet; the Windows accent on desktop). */
const val SCHEME_MONET = "monet"
/** A seed the user picked. */
const val SCHEME_CUSTOM = "custom"

val SchemePresets: List<SchemeSource> = listOf(
    SchemeSource(SCHEME_BASELINE, { tr("Baseline", "Базовые M3") }, 0xFF6750A4),
    SchemeSource(SCHEME_MONET, { tr("Wallpaper", "Обои (Monet)") }, 0xFF6750A4),
    SchemeSource("blue", { tr("Blue", "Синий") }, 0xFF0061A4),
    SchemeSource("teal", { tr("Teal", "Бирюзовый") }, 0xFF006A6A),
    SchemeSource("green", { tr("Green", "Зелёный") }, 0xFF386A20),
    SchemeSource("yellow", { tr("Yellow", "Жёлтый") }, 0xFF6D5E0F),
    SchemeSource("orange", { tr("Orange", "Оранжевый") }, 0xFF8B5000),
    SchemeSource("red", { tr("Red", "Красный") }, 0xFFB3261E),
    SchemeSource("pink", { tr("Pink", "Розовый") }, 0xFF984061),
    SchemeSource("ios", { tr("iOS blue", "iOS (синий)") }, 0xFF007AFF),
    SchemeSource("mono", { tr("Monochrome", "Монохром") }, 0xFF5F5F5F),
)

// ------------------------------------------------------------------ CIELAB ↔ sRGB

private fun lin(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
private fun delin(c: Double) = if (c <= 0.0031308) c * 12.92 else 1.055 * c.pow(1.0 / 2.4) - 0.055

private fun labOf(argb: Long): DoubleArray {
    val r = lin(((argb shr 16) and 0xFF) / 255.0)
    val g = lin(((argb shr 8) and 0xFF) / 255.0)
    val b = lin((argb and 0xFF) / 255.0)
    val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    fun f(t: Double) = if (t > 216.0 / 24389.0) cbrt(t) else (24389.0 / 27.0 * t + 16.0) / 116.0
    val fx = f(x); val fy = f(y); val fz = f(z)
    return doubleArrayOf(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
}

/** sRGB for L*, a, b — null when out of gamut. */
private fun rgbOf(l: Double, a: Double, b: Double): Long? {
    val fy = (l + 16.0) / 116.0
    val fx = fy + a / 500.0
    val fz = fy - b / 200.0
    fun inv(t: Double) = if (t * t * t > 216.0 / 24389.0) t * t * t else (116.0 * t - 16.0) / (24389.0 / 27.0)
    val x = inv(fx) * 0.95047
    val y = if (l > 8.0) fy * fy * fy else l / (24389.0 / 27.0)
    val z = inv(fz) * 1.08883
    val r = 3.2406 * x - 1.5372 * y - 0.4986 * z
    val g = -0.9689 * x + 1.8758 * y + 0.0415 * z
    val bb = 0.0557 * x - 0.2040 * y + 1.0570 * z
    val e = 0.0005
    if (r < -e || g < -e || bb < -e || r > 1 + e || g > 1 + e || bb > 1 + e) return null
    fun ch(v: Double) = (delin(v.coerceIn(0.0, 1.0)) * 255.0 + 0.5).toLong().coerceIn(0, 255)
    return 0xFF000000L or (ch(r) shl 16) or (ch(g) shl 8) or ch(bb)
}

/** A colour of tone [tone] (L*), hue [hue] (degrees) and as much of [chroma] as sRGB allows. */
fun toneColor(hue: Double, chroma: Double, tone: Double): Long {
    if (tone <= 0.0) return 0xFF000000
    if (tone >= 100.0) return 0xFFFFFFFF
    val h = hue * PI / 180.0
    var c = chroma
    while (c > 0.0) {
        rgbOf(tone, c * cos(h), c * sin(h))?.let { return it }
        c -= 1.0
    }
    return rgbOf(tone, 0.0, 0.0) ?: 0xFF808080
}

/** A tonal palette: one hue and chroma, any tone. */
class TonalPalette(val hue: Double, val chroma: Double) {
    fun tone(t: Int): Long = toneColor(hue, chroma, t.toDouble())
}

/** The five palettes of M3's "tonal spot" scheme from a seed. */
class SeedPalettes(seed: Long, mono: Boolean = false) {
    private val lab = labOf(seed)
    private val hue = (atan2(lab[2], lab[1]) * 180.0 / PI).let { if (it < 0) it + 360.0 else it }
    private val chroma = sqrt(lab[1] * lab[1] + lab[2] * lab[2])
    val primary = TonalPalette(hue, if (mono) 0.0 else maxOf(chroma, 40.0).coerceAtMost(60.0))
    val secondary = TonalPalette(hue, if (mono) 0.0 else 16.0)
    val tertiary = TonalPalette((hue + 60.0) % 360.0, if (mono) 0.0 else 26.0)
    val neutral = TonalPalette(hue, if (mono) 0.0 else 5.0)
    val neutralVariant = TonalPalette(hue, if (mono) 0.0 else 9.0)
    val error = TonalPalette(25.0, 70.0)
}

/** Every M3 role's baseline (light) colour → its colour in a scheme built from [p] (light or [dark]). */
fun schemeRoles(p: SeedPalettes, dark: Boolean): Map<Long, Long> {
    fun t(l: Int, d: Int) = if (dark) d else l
    return mapOf(
        M3.primary to p.primary.tone(t(40, 80)), M3.onPrimary to p.primary.tone(t(100, 20)),
        M3.primaryContainer to p.primary.tone(t(90, 30)), M3.onPrimaryContainer to p.primary.tone(t(30, 90)),
        0xFF625B71 to p.secondary.tone(t(40, 80)), M3.secondaryContainer to p.secondary.tone(t(90, 30)), M3.onSecondaryContainer to p.secondary.tone(t(30, 90)),
        0xFF7D5260 to p.tertiary.tone(t(40, 80)), M3.tertiaryContainer to p.tertiary.tone(t(90, 30)), M3.onTertiaryContainer to p.tertiary.tone(t(30, 90)),
        M3.surface to p.neutral.tone(t(98, 6)), M3.surfaceLow to p.neutral.tone(t(96, 10)), M3.surfaceContainer to p.neutral.tone(t(94, 12)),
        M3.surfaceHigh to p.neutral.tone(t(92, 17)), M3.surfaceHighest to p.neutral.tone(t(90, 22)),
        M3.onSurface to p.neutral.tone(t(10, 90)), M3.onSurfaceVariant to p.neutralVariant.tone(t(30, 80)),
        M3.outline to p.neutralVariant.tone(t(50, 60)), M3.outlineVariant to p.neutralVariant.tone(t(80, 30)),
        M3.inverseSurface to p.neutral.tone(t(20, 90)), M3.inverseOnSurface to p.neutral.tone(t(95, 20)), M3.inversePrimary to p.primary.tone(t(80, 40)),
        M3.error to p.error.tone(t(40, 80)), 0xFFF9DEDC to p.error.tone(t(90, 30)),
        0xFFD0BCFF to p.primary.tone(t(80, 40)),
    )
}

/** The baseline M3 light role → itself, so "baseline light" maps nothing. */
fun baselineRoles(dark: Boolean): Map<Long, Long> = if (dark) M3Dark else emptyMap()

/**
 * Switches the file's colour scheme: every Material colour already in the file (components, shapes painted with a
 * role colour, their dark versions too) moves to the same role of the new scheme, and new pieces come in it.
 */
fun EditorState.setColorScheme(source: String, seed: Long = document.colorSeed, record: Boolean = true) {
    val from = DesignColors.mapsFor(document.colorScheme, document.colorSeed)
    val to = DesignColors.mapsFor(source, seed)
    if (record) checkpoint()
    document = document.copy(
        colorScheme = source, colorSeed = seed,
        pages = document.pages.map { p -> p.copy(nodes = recolourScheme(p.nodes, from, to)) },
        updatedAt = app.maket.platform.nowMillis(),
    )
    DesignColors.useDocument(source, seed)
    if (record) app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
}

/** Saves the current custom seed as one of the file's own schemes. */
fun EditorState.saveSchemeSeed(seed: Long) {
    if (seed in document.schemeSeeds) return
    document = document.copy(schemeSeeds = document.schemeSeeds + seed, updatedAt = app.maket.platform.nowMillis())
}

/**
 * The file's colours for Material, like Android Studio's colors.xml: the baseline, the wallpaper (Monet), the
 * standard Android accents, iOS blue, or your own seed — light and dark built from the same accent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchemePicker(state: EditorState, onCustom: () -> Unit, modifier: Modifier = Modifier) {
    val doc = state.document
    val colors = MaterialTheme.colorScheme
    val cur = doc.colorScheme
    @Composable
    fun chip(key: String, label: String, seed: Long, selected: Boolean) {
        val maps = remember(key, seed, DesignColors.roles) { DesignColors.mapsFor(key, seed) }
        TonalChip(
            selected, { if (!selected) state.setColorScheme(key, seed) },
            label = { Text(label, maxLines = 1, softWrap = false) },
            leadingIcon = {
                // The scheme at a glance: primary, secondary and tertiary containers, and the dark primary
                Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                    listOf(
                        maps.first[M3.primary] ?: M3.primary, maps.first[M3.secondaryContainer] ?: M3.secondaryContainer,
                        maps.first[M3.tertiaryContainer] ?: M3.tertiaryContainer, maps.second[M3.primary] ?: 0xFFD0BCFF,
                    ).forEach { c ->
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color(c.toInt())).border(1.dp, colors.surface, CircleShape))
                    }
                }
            },
        )
    }
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chip("", tr("Like the app", "Как в приложении"), doc.colorSeed, cur == "")
        SchemePresets.forEach { p -> chip(p.key, p.title(), p.seed, cur == p.key) }
        doc.schemeSeeds.forEach { sd ->
            chip(SCHEME_CUSTOM, "#" + (sd and 0xFFFFFF).toString(16).padStart(6, '0').uppercase(), sd, cur == SCHEME_CUSTOM && doc.colorSeed == sd)
        }
        TonalChip(
            false, onCustom,
            label = { Text(tr("Own colour…", "Свой цвет…"), maxLines = 1, softWrap = false) },
            leadingIcon = { Icon(Icons.Outlined.Palette, null, Modifier.size(18.dp)) },
        )
    }
}
