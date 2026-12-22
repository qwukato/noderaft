// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import app.maket.model.Node
import app.maket.model.descendantIds
import app.maket.ui.tr
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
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

/** A Material colour role as Android names it, and its baseline (light) colour that identifies it in the library. */
data class RoleDef(val name: String, val base: Long)

val RoleDefs: List<RoleDef> = listOf(
    RoleDef("colorPrimary", M3.primary), RoleDef("colorOnPrimary", M3.onPrimary),
    RoleDef("colorPrimaryContainer", M3.primaryContainer), RoleDef("colorOnPrimaryContainer", M3.onPrimaryContainer),
    RoleDef("colorSecondary", 0xFF625B71), RoleDef("colorSecondaryContainer", M3.secondaryContainer), RoleDef("colorOnSecondaryContainer", M3.onSecondaryContainer),
    RoleDef("colorTertiary", 0xFF7D5260), RoleDef("colorTertiaryContainer", M3.tertiaryContainer), RoleDef("colorOnTertiaryContainer", M3.onTertiaryContainer),
    RoleDef("colorSurface", M3.surface), RoleDef("colorSurfaceContainerLow", M3.surfaceLow), RoleDef("colorSurfaceContainer", M3.surfaceContainer),
    RoleDef("colorSurfaceContainerHigh", M3.surfaceHigh), RoleDef("colorSurfaceContainerHighest", M3.surfaceHighest),
    RoleDef("colorOnSurface", M3.onSurface), RoleDef("colorOnSurfaceVariant", M3.onSurfaceVariant),
    RoleDef("colorOutline", M3.outline), RoleDef("colorOutlineVariant", M3.outlineVariant),
    RoleDef("colorSurfaceInverse", M3.inverseSurface), RoleDef("colorOnSurfaceInverse", M3.inverseOnSurface), RoleDef("colorPrimaryInverse", M3.inversePrimary),
    RoleDef("colorError", M3.error), RoleDef("colorErrorContainer", 0xFFF9DEDC),
)

/** Makes the open file's choice current (scheme, seed and its colors.xml values). */
fun EditorState.useFileColors() = DesignColors.useDocument(document.colorScheme, document.colorSeed, document.roleValues)

/**
 * The scheme for what you add from now on. Layers already in the file keep their colours — "Apply" recolours them
 * ([applyFileColors]), like re-theming in Android Studio.
 */
fun EditorState.setColorScheme(source: String, seed: Long = document.colorSeed, record: Boolean = true) {
    if (record) checkpoint()
    document = document.copy(colorScheme = source, colorSeed = seed, updatedAt = app.maket.platform.nowMillis())
    useFileColors()
    if (record) app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
}

/** Sets one value of colors.xml (night = colors-night.xml); null removes it (back to the scheme's own colour). */
fun EditorState.setRoleValue(role: String, night: Boolean, value: String?, record: Boolean = true) {
    val key = if (night) "$role.night" else role
    if (record) checkpoint()
    document = document.copy(roleValues = if (value == null) document.roleValues - key else document.roleValues + (key to value), updatedAt = app.maket.platform.nowMillis())
    useFileColors()
}

/**
 * Recolours Material colours to the file's current colours — the selection's layers (and everything inside them),
 * or the whole file: any colour that is a role in a scheme the editor knows (another accent, the wallpaper, the
 * baseline, light or dark) becomes the same role now. Other colours stay. Returns how many layers changed.
 */
fun EditorState.applyFileColors(selectionOnly: Boolean): Int {
    val c = roleSwap(DesignColors.knownMaps(document.schemeSeeds), DesignColors.roles to DesignColors.darkRoles)
    val ids: Set<String>? = if (selectionOnly) selection.flatMap { nodes.descendantIds(it) + it }.toSet() else null
    var changed = 0
    fun recolour(list: List<Node>): List<Node> {
        // The whole file: components with a palette of their own keep it. Picked by hand, they go back to the file's
        val own = if (ids != null) emptySet() else list.filter { !it.libProps["_colors"].isNullOrEmpty() }.flatMap { list.descendantIds(it.id) + it.id }.toSet()
        return list.map { n ->
            if ((ids != null && n.id !in ids) || n.id in own || ownKit(n.libKey)) n
            else {
                val r = n.recoloured(c).let { if (it.libProps.containsKey("_colors")) it.copy(libProps = it.libProps - "_colors") else it }
                if (r != n) changed++
                r
            }
        }
    }
    checkpoint()
    document = if (ids != null) document.copy(pages = document.pages.map { p -> if (p.id == page.id) p.copy(nodes = recolour(p.nodes)) else p })
    else document.copy(pages = document.pages.map { p -> p.copy(nodes = recolour(p.nodes)) })
    app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
    toast(if (changed == 0) tr("Already in these colours", "Уже в этих цветах") else tr("Recoloured: $changed", "Перекрашено слоёв: $changed"))
    return changed
}

private fun Node.recoloured(c: (Long) -> Long): Node = copy(
    fills = fills.map { f -> f.copy(color = c(f.color), stops = f.stops.map { s -> s.copy(color = c(s.color)) }) },
    strokes = strokes.map { s -> s.copy(color = c(s.color)) },
)

/** Any colour that is a role in one of the [known] schemes → the same role in [target]; a later scheme wins ties. */
private fun roleSwap(known: List<Pair<Map<Long, Long>, Map<Long, Long>>>, target: Pair<Map<Long, Long>, Map<Long, Long>>): (Long) -> Long {
    val roleOf = HashMap<Long, Pair<Long, Boolean>>()
    for ((l, d) in known) for (k in M3Dark.keys) {
        roleOf[(l[k] ?: k) or 0xFF000000L] = k to false
        (d[k] ?: M3Dark[k])?.let { roleOf[it or 0xFF000000L] = k to true }
    }
    return fun(x: Long): Long {
        val (k, dark) = roleOf[x or 0xFF000000L] ?: return x
        val now = if (dark) target.second[k] ?: M3Dark[k] ?: return x else target.first[k] ?: k
        return (now and 0xFFFFFF) or (x and 0xFF000000L)
    }
}

/** Material components in the selection: the ones whose palette [setComponentColors] changes. */
fun EditorState.paletteTargets(): List<Node> = selectedNodes.filter { it.libKey != null && !ownKit(it.libKey) }

/**
 * Gives placed Material components a palette of their own: [tag] is a scheme's key, "custom:rrggbb" or "" (the
 * file's). Their colours swap role for role — colours painted by hand stay — and every later change of their
 * settings is built in that palette.
 */
fun EditorState.setComponentColors(ids: List<String>, tag: String, record: Boolean = true) {
    val swaps = HashMap<String, (Long) -> Long>()
    for (id in ids) {
        val root = nodeMap[id] ?: continue
        // Read with the palette it has now last, so its own roles win ties
        val c = roleSwap(DesignColors.knownMaps(document.schemeSeeds) + DesignColors.mapsOf(root.libProps["_colors"]), DesignColors.mapsOf(tag))
        (nodes.descendantIds(id) + id).forEach { swaps[it] = c }
    }
    if (swaps.isEmpty()) return
    if (record) checkpoint()
    commit(nodes.map { n ->
        val c = swaps[n.id] ?: return@map n
        n.recoloured(c).let { if (n.id in ids) it.copy(libProps = if (tag.isEmpty()) it.libProps - "_colors" else it.libProps + ("_colors" to tag)) else it }
    }, record = false)
    if (record) app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
}

private fun tagOf(key: String, seed: Long) = if (key == SCHEME_CUSTOM) "$SCHEME_CUSTOM:" + (seed and 0xFFFFFF).toString(16).padStart(6, '0') else key

/** What a component's palette is called: a scheme, an own colour, or the file's. */
fun paletteTitle(tag: String?): String = when {
    tag.isNullOrEmpty() -> tr("Like the file", "Как в файле")
    tag.startsWith("$SCHEME_CUSTOM:") -> "#" + tag.substringAfter(':').uppercase()
    else -> schemeTitle(tag, 0L)
}

/** The line in a component's settings that shows its palette and opens [ComponentColorsSheet]. */
@Composable
fun ComponentColorsRow(state: EditorState, n: Node, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val tag = n.libProps["_colors"]
    val (l, d) = DesignColors.mapsOf(tag)
    PaletteRow(tr("Colours", "Цвета"), paletteTitle(tag), l, d, modifier) { open = true }
    if (open) ComponentColorsSheet(state) { open = false }
}

/** The palette of the selected Material components: the same sources as the file's colours, for these alone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComponentColorsSheet(state: EditorState, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val doc = state.document
    val picked = state.paletteTargets()
    val ids = picked.map { it.id }
    val tag = picked.firstOrNull()?.libProps?.get("_colors").orEmpty()
    val (light, dark) = DesignColors.mapsOf(tag)
    var own by remember { mutableStateOf(false) }
    if (own) {
        var first by remember { mutableStateOf(true) }
        ColorPickerHost(
            title = tr("Component colour", "Цвет компонента"), initial = Color(((light[M3.primary] ?: M3.primary)).toInt()), compact = true, documentColors = emptyList(),
            onChange = { c -> state.setComponentColors(ids, tagOf(SCHEME_CUSTOM, c.toArgbLong()), record = first); first = false },
        ) { own = false }
    }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.6f) {
        val about = if (picked.size > 1) tr("For the ${picked.size} selected ones", "Для выбранных: ${picked.size}") else tr("Only this one changes", "Меняется только он")
        if (app.maket.ui.theme.isExpressive) app.maket.ui.components.SheetHeading(tr("Component colours", "Цвета компонента"), Icons.Outlined.Palette, line = about, shape = app.maket.ui.components.UiShapes.Flower, tone = app.maket.ui.components.toneOf(2))
        else Text(tr("Component colours", "Цвета компонента"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
        if (!app.maket.ui.theme.isExpressive) Text(if (picked.size > 1) tr("For the ${picked.size} selected ones", "Для выбранных: ${picked.size}") else tr("Only this one changes", "Меняется только он"),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SchemePreview(light, false, Modifier.weight(1f))
                SchemePreview(dark, true, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
                Text(tr("Palette", "Палитра"), style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Spacer(Modifier.width(8.dp))
                Text(paletteTitle(tag), style = MaterialTheme.typography.titleSmall, color = colors.primary, maxLines = 1)
            }
            val named = listOf("", SCHEME_BASELINE, SCHEME_MONET)
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                named.forEach { key ->
                    val (l, d) = DesignColors.mapsOf(key)
                    TonalChip(tag == key, { if (tag != key) state.setComponentColors(ids, key) },
                        label = { Text(paletteTitle(key), maxLines = 1, softWrap = false) }, leadingIcon = { Dots(l, d, 16) })
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val mine = tag.takeIf { it.startsWith("$SCHEME_CUSTOM:") }
                (SchemePresets.filter { it.key !in named }.map { it.key to it.title() } +
                    (doc.schemeSeeds.map { tagOf(SCHEME_CUSTOM, it) } + listOfNotNull(mine)).distinct().map { it to paletteTitle(it) }).forEach { (t, label) ->
                    SourceSwatch(label, DesignColors.mapsOf(t), tag == t, onRemove = null) { if (tag != t) state.setComponentColors(ids, t) else if (t == mine) own = true }
                }
                app.maket.ui.components.Tip(tr("Own colour", "Свой цвет")) {
                    Box(
                        Modifier.size(52.dp).padding(6.dp).clip(CircleShape).background(colors.surfaceContainerHighest).clickable { own = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Add, tr("Own colour", "Свой цвет"), Modifier.size(22.dp), tint = colors.onSurfaceVariant) }
                }
            }
        }
    }
}

/** Saves the current custom seed as one of the file's own schemes. */
fun EditorState.saveSchemeSeed(seed: Long) {
    if (seed in document.schemeSeeds) return
    document = document.copy(schemeSeeds = document.schemeSeeds + seed, updatedAt = app.maket.platform.nowMillis())
}

/** Forgets one of the file's own colours. If it was in use, new components go back to the app's colours. */
fun EditorState.removeSchemeSeed(seed: Long) {
    checkpoint()
    document = document.copy(schemeSeeds = document.schemeSeeds - seed, updatedAt = app.maket.platform.nowMillis())
    if (document.colorScheme == SCHEME_CUSTOM && document.colorSeed == seed) setColorScheme("", record = false)
    app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK)
}

/** The current scheme's title. */
fun schemeTitle(key: String, seed: Long): String = when (key) {
    "" -> tr("Like the app", "Как в приложении")
    SCHEME_CUSTOM -> "#" + (seed and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
    else -> SchemePresets.firstOrNull { it.key == key }?.title?.invoke() ?: key
}

@Composable
private fun Dots(l: Map<Long, Long>, d: Map<Long, Long>, size: Int = 14) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
        listOf(l[M3.primary] ?: M3.primary, l[M3.secondaryContainer] ?: M3.secondaryContainer, l[M3.tertiaryContainer] ?: M3.tertiaryContainer, d[M3.primary] ?: 0xFFD0BCFF).forEach { c ->
            Box(Modifier.size(size.dp).clip(CircleShape).background(Color(c.toInt())).border(1.dp, colors.surface, CircleShape))
        }
    }
}

/**
 * One compact line for the file's colours: the scheme at a glance and its name; a tap opens the colours sheet.
 */
@Composable
fun FileColorsRow(state: EditorState, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val doc = state.document
    PaletteRow(
        tr("Colours", "Цвета"), schemeTitle(doc.colorScheme, doc.colorSeed) + if (doc.roleValues.isNotEmpty()) " · colors.xml" else "",
        DesignColors.roles, DesignColors.darkRoles, modifier, onOpen,
    )
}

/** A palette in one line: its colours, what it is for and its name. */
@Composable
private fun PaletteRow(title: String, name: String, l: Map<Long, Long>, d: Map<Long, Long>, modifier: Modifier, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(48.dp).clip(if (app.maket.ui.theme.isExpressive) CircleShape else MaterialTheme.shapes.medium).background(colors.surfaceContainerHighest)
            .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK); onOpen() }.padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dots(l, d, 18)
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(8.dp))
        app.maket.ui.components.FitText(
            name,
            MaterialTheme.typography.bodyMedium, colors.onSurfaceVariant, Modifier.weight(1f),
        )
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

/** A role's human name (the Android one stays underneath, like in Android Studio). */
private fun roleTitle(name: String): String = when (name) {
    "colorPrimary" -> tr("Primary", "Основной")
    "colorOnPrimary" -> tr("On primary", "Текст на основном")
    "colorPrimaryContainer" -> tr("Primary container", "Контейнер основного")
    "colorOnPrimaryContainer" -> tr("On primary container", "Текст в контейнере")
    "colorSecondary" -> tr("Secondary", "Вторичный")
    "colorSecondaryContainer" -> tr("Secondary container", "Вторичный контейнер")
    "colorOnSecondaryContainer" -> tr("On secondary container", "Текст во вторичном")
    "colorTertiary" -> tr("Tertiary", "Акцентный")
    "colorTertiaryContainer" -> tr("Tertiary container", "Акцентный контейнер")
    "colorOnTertiaryContainer" -> tr("On tertiary container", "Текст в акцентном")
    "colorSurface" -> tr("Background", "Фон")
    "colorSurfaceContainerLow" -> tr("Surface low", "Поверхность, низкая")
    "colorSurfaceContainer" -> tr("Surface", "Поверхность")
    "colorSurfaceContainerHigh" -> tr("Surface high", "Поверхность, высокая")
    "colorSurfaceContainerHighest" -> tr("Surface highest", "Поверхность, выше всех")
    "colorOnSurface" -> tr("Text", "Текст")
    "colorOnSurfaceVariant" -> tr("Secondary text", "Второстепенный текст")
    "colorOutline" -> tr("Outline", "Обводка")
    "colorOutlineVariant" -> tr("Divider", "Разделитель")
    "colorSurfaceInverse" -> tr("Inverse surface", "Тёмная плашка (snackbar)")
    "colorOnSurfaceInverse" -> tr("On inverse", "Текст на плашке")
    "colorPrimaryInverse" -> tr("Inverse primary", "Основной на плашке")
    "colorError" -> tr("Error", "Ошибка")
    "colorErrorContainer" -> tr("Error container", "Контейнер ошибки")
    else -> name
}

/** Roles grouped the way people think of them. */
private val RoleGroups: List<Pair<() -> String, List<String>>> = listOf(
    { tr("Accents", "Акценты") } to listOf("colorPrimary", "colorOnPrimary", "colorPrimaryContainer", "colorOnPrimaryContainer",
        "colorSecondary", "colorSecondaryContainer", "colorOnSecondaryContainer", "colorTertiary", "colorTertiaryContainer", "colorOnTertiaryContainer"),
    { tr("Surfaces", "Фон и текст") } to listOf("colorSurface", "colorSurfaceContainerLow", "colorSurfaceContainer",
        "colorSurfaceContainerHigh", "colorSurfaceContainerHighest", "colorOnSurface", "colorOnSurfaceVariant", "colorOutline", "colorOutlineVariant"),
    { tr("Other", "Прочее") } to listOf("colorSurfaceInverse", "colorOnSurfaceInverse", "colorPrimaryInverse", "colorError", "colorErrorContainer"),
)

/** A live mini screen in the scheme's colours: what new components will look like (light or dark). */
@Composable
private fun SchemePreview(m: Map<Long, Long>, dark: Boolean, modifier: Modifier = Modifier) {
    fun c(k: Long) = Color(((if (dark) m[k] ?: M3Dark[k] ?: k else m[k] ?: k)).toInt())
    Column(
        modifier.clip(MaterialTheme.shapes.large).background(c(M3.surface)).border(1.dp, c(M3.outlineVariant), MaterialTheme.shapes.large).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (dark) tr("Dark", "Тёмная") else tr("Light", "Светлая"), style = MaterialTheme.typography.labelLarge, color = c(M3.onSurface), maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 40.dp, height = 22.dp).clip(CircleShape).background(c(M3.primary)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 18.dp, height = 4.dp).clip(CircleShape).background(c(M3.onPrimary)))
            }
            Box(Modifier.size(width = 30.dp, height = 22.dp).clip(CircleShape).background(c(M3.secondaryContainer)))
            Box(Modifier.size(22.dp).clip(MaterialTheme.shapes.small).background(c(M3.tertiaryContainer)))
        }
    }
}

/**
 * The swatch of a source: its main colours in a circle, the selected one ringed with a tick. One of the file's own
 * colours has a small cross that removes it.
 */
@Composable
private fun SourceSwatch(label: String, maps: Pair<Map<Long, Long>, Map<Long, Long>>, selected: Boolean, onRemove: (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val l = maps.first
    val ring by androidx.compose.animation.core.animateDpAsState(if (selected) 3.dp else 0.dp, app.maket.ui.Motion.fastSpatial(), label = "ring")
    Box(Modifier.size(52.dp)) {
        app.maket.ui.components.Tip(label) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onClick)
                    .border(ring.coerceAtLeast(0.dp), if (selected) colors.primary else Color.Transparent, CircleShape).padding(6.dp).clip(CircleShape)
                    .semantics { contentDescription = label },
            ) {
                Column(Modifier.matchParentSize()) {
                    Box(Modifier.fillMaxWidth().weight(1f).background(Color((l[M3.primary] ?: M3.primary).toInt())))
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color((l[M3.secondaryContainer] ?: M3.secondaryContainer).toInt())))
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color((l[M3.tertiaryContainer] ?: M3.tertiaryContainer).toInt())))
                    }
                }
                if (selected) Box(Modifier.align(Alignment.Center).size(20.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = colors.onPrimary)
                }
            }
        }
        if (onRemove != null) Box(Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.TopEnd) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(colors.inverseSurface), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, tr("Remove the colour", "Удалить цвет"), Modifier.size(12.dp), tint = colors.inverseOnSurface)
            }
        }
    }
}

/**
 * The file's colours, like Android Studio's res/values: a source (baseline, wallpaper, Android accents, iOS, your
 * own seed), then colors.xml / colors-night.xml — each role a hex colour or an attribute (the device accent, another
 * role). New components take them; "Apply" recolours what's already in the file or the selection.
 * Laid out to read top to bottom: what it looks like → pick a base → (optional) fine-tune roles → apply.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileColorsSheet(state: EditorState, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val doc = state.document
    var pickSeed by remember { mutableStateOf(false) }
    // One of the file's own colours being edited: the new one takes its place
    var replacing by remember { mutableStateOf<Long?>(null) }
    var group by remember { mutableStateOf(0) }
    var editRole by remember { mutableStateOf<Pair<RoleDef, Boolean>?>(null) }
    var fine by remember { mutableStateOf(doc.roleValues.isNotEmpty()) }
    ColorPickerFor(state, if (pickSeed) ColorTarget.SchemeSeed else null, compact = true) {
        pickSeed = false
        val old = replacing
        if (old != null && state.document.colorScheme == SCHEME_CUSTOM && state.document.colorSeed != old) state.document = state.document.copy(schemeSeeds = state.document.schemeSeeds - old)
        replacing = null
    }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.62f) {
        val expandSheet = app.maket.ui.components.LocalSheetExpand.current
        val scroll = rememberScrollState()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        // Where the fine-tuning card starts: opening it brings it to the top
        var fineTop by remember { mutableStateOf(0) }
        if (app.maket.ui.theme.isExpressive) app.maket.ui.components.SheetHeading(tr("File colours", "Цвета файла"), Icons.Outlined.Palette, line = tr("New components take these colours", "Их берут новые компоненты"), shape = app.maket.ui.components.UiShapes.Flower, tone = app.maket.ui.components.toneOf(2))
        else Text(tr("File colours", "Цвета файла"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
        if (!app.maket.ui.theme.isExpressive) Text(tr("New components take these colours", "Их берут новые компоненты"),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
            // 1. What it looks like, light and dark side by side
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SchemePreview(DesignColors.roles, false, Modifier.weight(1f))
                SchemePreview(DesignColors.darkRoles, true, Modifier.weight(1f))
            }
            // 2. The base: the ready-made sources by name, then plain colours (the name of the chosen one is in the heading)
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
                Text(tr("Base", "Основа"), style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Spacer(Modifier.width(8.dp))
                Text(schemeTitle(doc.colorScheme, doc.colorSeed), style = MaterialTheme.typography.titleSmall, color = colors.primary, maxLines = 1)
            }
            val named = listOf("", SCHEME_BASELINE, SCHEME_MONET)
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                named.forEach { key ->
                    val maps = remember(key, doc.colorSeed, DesignColors.roles) { DesignColors.mapsFor(key, doc.colorSeed) }
                    TonalChip(doc.colorScheme == key, { if (doc.colorScheme != key) state.setColorScheme(key) },
                        label = { Text(schemeTitle(key, 0L), maxLines = 1, softWrap = false) },
                        leadingIcon = { Dots(maps.first, maps.second, 16) })
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                @Composable
                fun src(key: String, label: String, seed: Long, selected: Boolean, own: Boolean = false) {
                    val maps = remember(key, seed, DesignColors.roles) { DesignColors.mapsFor(key, seed) }
                    SourceSwatch(label, maps, selected, onRemove = if (own) ({ state.removeSchemeSeed(seed) }) else null) {
                        // A second tap on your own colour edits it
                        if (!selected) state.setColorScheme(key, seed) else if (own) { replacing = seed; pickSeed = true }
                    }
                }
                SchemePresets.filter { it.key !in named }.forEach { p -> src(p.key, p.title(), p.seed, doc.colorScheme == p.key) }
                doc.schemeSeeds.forEach { sd ->
                    androidx.compose.runtime.key(sd) { src(SCHEME_CUSTOM, schemeTitle(SCHEME_CUSTOM, sd), sd, doc.colorScheme == SCHEME_CUSTOM && doc.colorSeed == sd, own = true) }
                }
                app.maket.ui.components.Tip(tr("Own colour", "Свой цвет")) {
                    Box(
                        Modifier.size(52.dp).padding(6.dp).clip(CircleShape).background(colors.surfaceContainerHighest).clickable { replacing = null; pickSeed = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Add, tr("Own colour", "Свой цвет"), Modifier.size(22.dp), tint = colors.onSurfaceVariant) }
                }
            }
            // 3. Apply: never automatic, so nothing already made changes by surprise
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHigh)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Recolour what's there", "Перекрасить готовое"), style = MaterialTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
                val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)
                androidx.compose.material3.FilledTonalButton(onClick = { state.applyFileColors(true) }, enabled = state.selection.isNotEmpty(), contentPadding = pad, modifier = Modifier.height(40.dp)) {
                    Text(tr("Selection", "Выбранное"), maxLines = 1, softWrap = false)
                }
                androidx.compose.material3.Button(onClick = { state.applyFileColors(false) }, contentPadding = pad, modifier = Modifier.height(40.dp)) {
                    Text(tr("All", "Всё"), maxLines = 1, softWrap = false)
                }
            }
            // 4. Fine-tuning, like res/values/colors.xml and values-night/colors.xml — folded away until wanted
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
                    .onGloballyPositioned { fineTop = it.positionInParent().y.toInt() }
                    .clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHigh),
            ) {
                val turn by androidx.compose.animation.core.animateFloatAsState(if (fine) 180f else 0f, app.maket.ui.Motion.fastSpatial(), label = "fine")
                Row(
                    Modifier.fillMaxWidth().clickable {
                        fine = !fine
                        app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
                        if (fine) {
                            // The list opens below the fold of a half-high sheet: pull the sheet up and bring the card to the top
                            expandSheet()
                            scope.launch {
                                kotlinx.coroutines.delay(60)
                                // The page grows while the card unfolds: follow it to the card's top
                                val end = androidx.compose.runtime.withFrameMillis { it } + 420
                                while (androidx.compose.runtime.withFrameMillis { it } < end) scroll.scrollBy((minOf(fineTop, scroll.maxValue) - scroll.value) * 0.22f)
                            }
                        }
                    }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Fine-tune roles", "Тонкая настройка ролей"), style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                        Text(
                            if (doc.roleValues.isEmpty()) "colors.xml · values-night" else tr("Changed: ${doc.roleValues.size}", "Изменено: ${doc.roleValues.size}"),
                            style = MaterialTheme.typography.bodySmall, color = if (doc.roleValues.isEmpty()) colors.onSurfaceVariant else colors.primary, maxLines = 1,
                        )
                    }
                    if (doc.roleValues.isNotEmpty()) app.maket.ui.components.Tip(tr("Reset all to the base", "Сбросить всё к основе")) {
                        androidx.compose.material3.IconButton(onClick = {
                            state.checkpoint(); state.document = state.document.copy(roleValues = emptyMap()); state.useFileColors()
                            app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK)
                        }) { Icon(Icons.Outlined.Refresh, tr("Reset all to the base", "Сбросить всё к основе"), Modifier.size(20.dp)) }
                    }
                    Icon(Icons.Outlined.ExpandMore, if (fine) tr("Fold", "Свернуть") else tr("Unfold", "Развернуть"), Modifier.graphicsLayer { rotationZ = turn }, tint = colors.onSurfaceVariant)
                }
                androidx.compose.animation.AnimatedVisibility(
                    fine,
                    // Unfolds downward from its header, no bounce: nothing above it moves
                    enter = androidx.compose.animation.expandVertically(app.maket.ui.Motion.intSizeSmooth, expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(app.maket.ui.Motion.effects()),
                    exit = androidx.compose.animation.shrinkVertically(app.maket.ui.Motion.intSizeSmooth, shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(app.maket.ui.Motion.fastEffects()),
                ) {
                    Column(Modifier.padding(bottom = 12.dp)) {
                        // One group at a time, so the list stays short
                        app.maket.ui.components.ConnectedToggle(RoleGroups.map { it.first() }, group, { group = it }, Modifier.padding(horizontal = 12.dp), height = 40.dp)
                        // Column heads: two swatches per role — light (values) and dark (values-night)
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.weight(1f))
                            Text(tr("Light", "Светлая"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.width(52.dp), maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Dark", "Тёмная"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.width(52.dp), maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        val l = DesignColors.roles
                        val d = DesignColors.darkRoles
                        RoleGroups[group].second.mapNotNull { n -> RoleDefs.firstOrNull { it.name == n } }.forEach { r ->
                            val vL = doc.roleValues[r.name]
                            val vD = doc.roleValues[r.name + ".night"]
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(roleTitle(r.name), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, maxLines = 2)
                                    app.maket.ui.components.FitText(r.name, MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), colors.onSurfaceVariant)
                                }
                                @Composable
                                fun sw(c: Long, custom: Boolean, night: Boolean) {
                                    Box(
                                        Modifier.size(width = 52.dp, height = 36.dp).clip(MaterialTheme.shapes.small).background(Color(c.toInt()))
                                            .border(if (custom) 2.dp else 1.dp, if (custom) colors.primary else colors.outlineVariant, MaterialTheme.shapes.small)
                                            .clickable { editRole = r to night },
                                        contentAlignment = Alignment.TopEnd,
                                    ) {
                                        if (custom) Box(Modifier.padding(4.dp).size(8.dp).clip(CircleShape).background(colors.primary).border(1.dp, colors.onPrimary, CircleShape))
                                    }
                                }
                                sw(l[r.base] ?: r.base, vL != null, false)
                                Spacer(Modifier.width(8.dp))
                                sw(d[r.base] ?: M3Dark[r.base] ?: r.base, vD != null, true)
                            }
                        }
                    }
                }
            }
        }
    }
    editRole?.let { (r, night) -> RoleValueDialog(state, r, night) { editRole = null } }
}

/** One role's value: the base's own, a hex colour, or an attribute (the device accent, another role) — each shown as its colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleValueDialog(state: EditorState, r: RoleDef, night: Boolean, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val key = if (night) r.name + ".night" else r.name
    val cur = state.document.roleValues[key]
    var hex by remember { mutableStateOf(cur?.takeIf { it.startsWith("#") }?.removePrefix("#") ?: "") }
    val parsed = hex.removePrefix("#").takeIf { it.length == 6 && it.all { ch -> ch.isDigit() || ch.lowercaseChar() in 'a'..'f' } }?.toLong(16)?.let { it or 0xFF000000L }
    val base = if (night) DesignColors.darkRoles else DesignColors.roles
    fun roleColor(rd: RoleDef) = if (night) base[rd.base] ?: M3Dark[rd.base] ?: rd.base else base[rd.base] ?: rd.base
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(roleTitle(r.name), style = MaterialTheme.typography.titleLarge)
                Text(r.name + if (night) " · values-night" else " · values", style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = colors.onSurfaceVariant)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(Color((parsed ?: roleColor(r)).toInt())).border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium))
                    Spacer(Modifier.width(12.dp))
                    androidx.compose.material3.OutlinedTextField(hex, { hex = it.trim().removePrefix("#").take(6) }, prefix = { Text("#") },
                        label = { Text(tr("Own colour", "Свой цвет")) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text(tr("Or take it from", "Или взять из"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                // The device accent first, then the other roles — each with its colour, so you see what you pick
                val accent = DesignColors.systemAccent(night)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable
                    fun attr(value: String, label: String, c: Long) {
                        TonalChip(cur == value, { state.setRoleValue(r.name, night, value); onDismiss() },
                            label = { Text(label, maxLines = 1, softWrap = false) },
                            leadingIcon = { Box(Modifier.size(16.dp).clip(CircleShape).background(Color(c.toInt())).border(1.dp, colors.outlineVariant, CircleShape)) })
                    }
                    attr("?android:attr/colorAccent", tr("System accent", "Акцент системы"), accent)
                    RoleDefs.filter { it != r }.forEach { o -> attr("?attr/" + o.name, roleTitle(o.name), roleColor(o)) }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = parsed != null, onClick = {
                state.setRoleValue(r.name, night, "#" + hex.uppercase())
                onDismiss()
            }) { Text(tr("Set colour", "Задать цвет")) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(enabled = cur != null, onClick = { state.setRoleValue(r.name, night, null); onDismiss() }) { Text(tr("Back to base", "Как в основе")) }
        },
    )
}
