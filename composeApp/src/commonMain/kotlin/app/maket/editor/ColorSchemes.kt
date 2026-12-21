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
    val target = DesignColors.roles to DesignColors.darkRoles
    // colour → (role, dark?) from every scheme known; the current one last so it wins ties
    val roleOf = HashMap<Long, Pair<Long, Boolean>>()
    for ((l, d) in DesignColors.knownMaps(document.schemeSeeds)) {
        for (k in M3Dark.keys) {
            roleOf[(l[k] ?: k) or 0xFF000000L] = k to false
            (d[k] ?: M3Dark[k])?.let { roleOf[it or 0xFF000000L] = k to true }
        }
    }
    fun c(x: Long): Long {
        val (k, dark) = roleOf[x or 0xFF000000L] ?: return x
        val now = if (dark) target.second[k] ?: M3Dark[k] ?: return x else target.first[k] ?: k
        return (now and 0xFFFFFF) or (x and 0xFF000000L)
    }
    val ids: Set<String>? = if (selectionOnly) selection.flatMap { nodes.descendantIds(it) + it }.toSet() else null
    var changed = 0
    fun recolour(list: List<Node>) = list.map { n ->
        if ((ids != null && n.id !in ids) || n.libKey?.startsWith("ios-") == true) n
        else {
            val r = n.copy(
                fills = n.fills.map { f -> f.copy(color = c(f.color), stops = f.stops.map { s -> s.copy(color = c(s.color)) }) },
                strokes = n.strokes.map { s -> s.copy(color = c(s.color)) },
            )
            if (r != n) changed++
            r
        }
    }
    checkpoint()
    document = if (ids != null) document.copy(pages = document.pages.map { p -> if (p.id == page.id) p.copy(nodes = recolour(p.nodes)) else p })
    else document.copy(pages = document.pages.map { p -> p.copy(nodes = recolour(p.nodes)) })
    app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
    toast(if (changed == 0) tr("Already in these colours", "Уже в этих цветах") else tr("Recoloured: $changed", "Перекрашено слоёв: $changed"))
    return changed
}

/** Saves the current custom seed as one of the file's own schemes. */
fun EditorState.saveSchemeSeed(seed: Long) {
    if (seed in document.schemeSeeds) return
    document = document.copy(schemeSeeds = document.schemeSeeds + seed, updatedAt = app.maket.platform.nowMillis())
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
    val colors = MaterialTheme.colorScheme
    val doc = state.document
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHigh)
            .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK); onOpen() }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dots(DesignColors.roles, DesignColors.darkRoles, 16)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Colours for new components", "Цвета новых компонентов"), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
            Text(schemeTitle(doc.colorScheme, doc.colorSeed) + if (doc.roleValues.isNotEmpty()) " · colors.xml" else "",
                style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
    }
}

/**
 * The file's colours, like Android Studio's res/values: a source (baseline, wallpaper, Android accents, iOS, your
 * own seed), then colors.xml / colors-night.xml — each role a hex colour or an attribute (the device accent, another
 * role). New components take them; "Apply" recolours what's already in the file or the selection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileColorsSheet(state: EditorState, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val doc = state.document
    var night by remember { mutableStateOf(false) }
    var pickSeed by remember { mutableStateOf(false) }
    var editRole by remember { mutableStateOf<RoleDef?>(null) }
    ColorPickerFor(state, if (pickSeed) ColorTarget.SchemeSeed else null, compact = true) { pickSeed = false }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow) {
        Text(tr("Colours", "Цвета"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp))
        Text(tr("For components you add next. Apply to recolour what's already there.", "Для компонентов, которые вы добавите. «Применить» перекрасит уже добавленные."),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            // Source
            Text(tr("Scheme", "Схема"), style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                @Composable
                fun chip(key: String, label: String, seed: Long, selected: Boolean) {
                    val maps = remember(key, seed, DesignColors.roles) { DesignColors.mapsFor(key, seed) }
                    TonalChip(selected, { if (!selected) state.setColorScheme(key, seed) },
                        label = { Text(label, maxLines = 1, softWrap = false) }, leadingIcon = { Dots(maps.first, maps.second, 12) })
                }
                chip("", tr("Like the app", "Как в приложении"), doc.colorSeed, doc.colorScheme == "")
                SchemePresets.forEach { p -> chip(p.key, p.title(), p.seed, doc.colorScheme == p.key) }
                doc.schemeSeeds.forEach { sd -> chip(SCHEME_CUSTOM, schemeTitle(SCHEME_CUSTOM, sd), sd, doc.colorScheme == SCHEME_CUSTOM && doc.colorSeed == sd) }
                TonalChip(false, { pickSeed = true }, label = { Text(tr("Own colour", "Свой цвет"), maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) })
            }
            // colors.xml / colors-night.xml
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("res/values", style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.weight(1f))
                app.maket.ui.components.ConnectedToggle(listOf("colors.xml", "colors-night.xml"), if (night) 1 else 0, { night = it == 1 }, height = 32.dp)
            }
            val l = DesignColors.roles
            val d = DesignColors.darkRoles
            RoleDefs.forEach { r ->
                val key = if (night) r.name + ".night" else r.name
                val v = doc.roleValues[key]
                val c = if (night) d[r.base] ?: M3Dark[r.base] ?: r.base else l[r.base] ?: r.base
                Row(
                    Modifier.fillMaxWidth().clickable { editRole = r }.padding(horizontal = 24.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(28.dp).clip(MaterialTheme.shapes.small).background(Color(c.toInt())).border(1.dp, colors.outlineVariant, MaterialTheme.shapes.small))
                    Spacer(Modifier.width(12.dp))
                    Text(r.name, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), modifier = Modifier.weight(1f), maxLines = 1)
                    Text(v ?: tr("scheme", "схема"), style = MaterialTheme.typography.labelMedium, color = if (v != null) colors.primary else colors.onSurfaceVariant, maxLines = 1)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        // Apply: never automatic, so nothing already made changes by surprise
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = { state.applyFileColors(true) }, enabled = state.selection.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text(tr("To selection", "К выделенному"), maxLines = 1)
            }
            androidx.compose.material3.Button(onClick = { state.applyFileColors(false) }, modifier = Modifier.weight(1f)) {
                Text(tr("To whole file", "Ко всему файлу"), maxLines = 1)
            }
        }
    }
    editRole?.let { r -> RoleValueDialog(state, r, night) { editRole = null } }
}

/** One role's value: the scheme's own, a hex colour, or an attribute (the device accent, another role). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleValueDialog(state: EditorState, r: RoleDef, night: Boolean, onDismiss: () -> Unit) {
    val key = if (night) r.name + ".night" else r.name
    val cur = state.document.roleValues[key]
    var hex by remember { mutableStateOf(cur?.takeIf { it.startsWith("#") } ?: "") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(r.name + if (night) " (night)" else "", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.OutlinedTextField(hex, { hex = it.trim() }, label = { Text(tr("Colour, #RRGGBB", "Цвет, #RRGGBB")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(tr("Or an attribute", "Или атрибут"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("?android:attr/colorAccent") + RoleDefs.filter { it != r }.take(10).map { "?attr/" + it.name }).forEach { a ->
                        TonalChip(cur == a, { state.setRoleValue(r.name, night, a); onDismiss() }, label = { Text(a.removePrefix("?").replace("android:attr/colorAccent", tr("System accent", "Акцент системы")), maxLines = 1, softWrap = false) })
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                val h = hex.removePrefix("#")
                if (h.length == 6 || h.length == 8) state.setRoleValue(r.name, night, "#" + h.uppercase())
                onDismiss()
            }) { Text(tr("Set", "Задать")) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { state.setRoleValue(r.name, night, null); onDismiss() }) { Text(tr("From scheme", "Из схемы")) }
        },
    )
}
