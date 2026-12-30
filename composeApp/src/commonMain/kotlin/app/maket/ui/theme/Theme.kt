// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.theme

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.border

import androidx.compose.ui.graphics.toArgb

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Typography
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import app.maket.platform.appFontFamily
import app.maket.platform.dynamicColorScheme

/** Material 3 baseline scheme — the lavender seed (#6750A4). */
val LavenderLight = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF4F378B),
    inversePrimary = Color(0xFFD0BCFF),
    secondary = Color(0xFF625B71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF4A4458),
    tertiary = Color(0xFF7D5260),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E4),
    onTertiaryContainer = Color(0xFF633B48),
    background = Color(0xFFFEF7FF),
    onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFEF7FF),
    onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF49454F),
    surfaceTint = Color(0xFF6750A4),
    inverseSurface = Color(0xFF322F35),
    inverseOnSurface = Color(0xFFF5EFF7),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF8C1D18),
    outline = Color(0xFF79747E),
    outlineVariant = Color(0xFFCAC4D0),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFEF7FF),
    surfaceDim = Color(0xFFDED8E1),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F2FA),
    surfaceContainer = Color(0xFFF3EDF7),
    surfaceContainerHigh = Color(0xFFECE6F0),
    surfaceContainerHighest = Color(0xFFE6E0E9),
)

val LavenderDark = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    inversePrimary = Color(0xFF6750A4),
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8),
    onTertiary = Color(0xFF492532),
    tertiaryContainer = Color(0xFF633B48),
    onTertiaryContainer = Color(0xFFFFD8E4),
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF49454F),
    onSurfaceVariant = Color(0xFFCAC4D0),
    surfaceTint = Color(0xFFD0BCFF),
    inverseSurface = Color(0xFFE6E0E9),
    inverseOnSurface = Color(0xFF322F35),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = Color(0xFF938F99),
    outlineVariant = Color(0xFF49454F),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF3B383E),
    surfaceDim = Color(0xFF141218),
    surfaceContainerLowest = Color(0xFF0F0D13),
    surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF211F26),
    surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> app.maket.platform.systemDark()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Play mode covers the screen: the clock and the battery go by its background, not by the theme. */
internal var playBars = false

@Composable
fun MaketTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    dynamic: Boolean = false,
    expressive: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = isDark(mode)
    val base0 = (if (dynamic) dynamicColorScheme(dark) else null) ?: if (dark) LavenderDark else LavenderLight
    // Expressive: chosen things stand out — the secondary container (selected chips, tabs, toggles, nav indicator)
    // is pulled toward the primary colour instead of the pale lilac, with the primary's own on-colour for contrast
    // Both designs use the scheme's own tones (no darkened containers)
    val scheme = base0
    val typography = remember(expressive) {
        val family = appFontFamily()
        val base = Typography()
        fun TextStyle.f() = copy(fontFamily = family)
        // Expressive keeps the M3 type scale (sizes, line heights, tracking) and sets the headlines — screen and
        // sheet titles — in the emphasized style (weight 500); everything else stays baseline
        val med = androidx.compose.ui.text.font.FontWeight.Medium
        fun TextStyle.e() = if (expressive) copy(fontWeight = med) else this
        Typography(
            displayLarge = base.displayLarge.f(),
            displayMedium = base.displayMedium.f(),
            displaySmall = base.displaySmall.f(),
            headlineLarge = base.headlineLarge.f().e(),
            headlineMedium = base.headlineMedium.f().e(),
            headlineSmall = base.headlineSmall.f().e(),
            titleLarge = base.titleLarge.f(),
            titleMedium = base.titleMedium.f(),
            titleSmall = base.titleSmall.f(),
            bodyLarge = base.bodyLarge.f(),
            bodyMedium = base.bodyMedium.f(),
            bodySmall = base.bodySmall.f(),
            labelLarge = base.labelLarge.f(),
            labelMedium = base.labelMedium.f(),
            labelSmall = base.labelSmall.f(),
        )
    }
    // The desktop window's own title bar takes the app's colours
    androidx.compose.runtime.SideEffect {
        // (while Play mode is open on a phone, its own background decides)
        if (!playBars) app.maket.platform.onWindowColors(scheme.surfaceContainer.toArgbLong(), scheme.onSurface.toArgbLong(), scheme.surface.luminance() < 0.5f)
    }
    app.maket.ui.Motion.expressive = expressive
    // The M3 shape scale (both designs share it; Expressive adds fuller shapes on top in its own components)
    androidx.compose.runtime.CompositionLocalProvider(LocalExpressive provides expressive) {
        MaterialTheme(
            colorScheme = scheme, typography = typography, content = content,
            shapes = androidx.compose.material3.Shapes(
                extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                small = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                large = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            ),
        )
    }
}

/** Which design the interface follows: Material 3 (false) or Material 3 Expressive (true). Chosen in Settings. */
val LocalExpressive = androidx.compose.runtime.staticCompositionLocalOf { false }

/** True in the Material 3 Expressive design, false in the strict Material 3 one. */
val isExpressive: Boolean
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalExpressive.current

/**
 * Bars and sheets over the canvas. The canvas is a neutral grey, so the chrome takes the tone that stands
 * clearly apart from it: the lowest container (white) in light, a high container in dark.
 */
@Composable @androidx.compose.runtime.ReadOnlyComposable
fun chromeColor(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.surface.luminance() < 0.5f) c.surfaceContainerHigh else c.surfaceContainerLowest
}

/**
 * The fill of things that sit on the chrome or a page — filled cards, search bars, tiles: one tone above
 * [chromeColor], so in dark (where the chrome is already surface container high) they don't vanish into it.
 */
@Composable @androidx.compose.runtime.ReadOnlyComposable
fun fillColor(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.surface.luminance() < 0.5f) c.surfaceContainerHighest else c.surfaceContainerHigh
}

/**
 * The ground of every sheet, whatever is in it: over the canvas or over a scrim, in the editor or at home. In dark it is the
 * tone and not a shadow or an outline that lifts it off the canvas (Material's depth by tone).
 */
@Composable @androidx.compose.runtime.ReadOnlyComposable
fun sheetColor(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.surface.luminance() < 0.5f) c.surfaceContainerHigh else if (LocalExpressive.current) c.surfaceContainer else c.surfaceContainerLow
}

/**
 * The colours of what lies on a sheet ([sheetColor]): in dark every container goes a step up with the sheet, or cards and
 * fields would sink into it; in light Expressive has white cards on the tinted sheet, Material 3 cards a step darker than it.
 */
@Composable
fun SheetTheme(content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme; val e = LocalExpressive.current
    val on = androidx.compose.runtime.remember(c, e) {
        if (c.surface.luminance() < 0.5f) c.copy(
            surfaceContainerLowest = c.surfaceContainer, surfaceContainerLow = c.surfaceContainerHigh, surfaceContainer = c.surfaceContainerHighest,
            surfaceContainerHigh = androidx.compose.ui.graphics.lerp(c.surfaceContainerHighest, c.onSurface, 0.02f),
            surfaceContainerHighest = androidx.compose.ui.graphics.lerp(c.surfaceContainerHighest, c.onSurface, 0.08f),
        ) else c.copy(surfaceContainer = if (e) c.surfaceContainerLowest else c.surfaceContainerHigh)
    }
    MaterialTheme(colorScheme = on, content = content)
}

/** The background of a full page: surface in Material 3, the container tone Expressive lists sit on. */
@Composable @androidx.compose.runtime.ReadOnlyComposable
fun pageColor(): Color = if (LocalExpressive.current) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface

private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

// ---------------------------------------------------------------------------------------------
// Accent schemes: the lavender M3 scheme turned to another hue. Every tone (light/dark, container,
// surface tint) stays where Material 3 puts it, so any accent — Windows', a picked one — looks right.

private fun hsl(c: Color): FloatArray {
    val r = c.red; val g = c.green; val b = c.blue
    val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
    val l = (mx + mn) / 2f
    if (mx == mn) return floatArrayOf(0f, 0f, l)
    val d = mx - mn
    val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
    var h = when (mx) {
        r -> (g - b) / d + (if (g < b) 6f else 0f)
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    h *= 60f
    return floatArrayOf(h, s, l)
}

private fun fromHsl(h: Float, s: Float, l: Float, a: Float): Color {
    fun f(n: Int): Float {
        val k = (n + h / 30f) % 12f
        val aa = s * minOf(l, 1f - l)
        return l - aa * maxOf(-1f, minOf(k - 3f, 9f - k, 1f))
    }
    return Color(f(0).coerceIn(0f, 1f), f(8).coerceIn(0f, 1f), f(4).coerceIn(0f, 1f), a)
}

private val LavenderHue = hsl(Color(0xFF6750A4))[0]

/** The lavender scheme in the hue of [accent] (ARGB). A greyish accent keeps lavender. */
fun accentScheme(accent: Long, dark: Boolean): ColorScheme {
    val base = if (dark) LavenderDark else LavenderLight
    val a = hsl(Color(accent.toInt()))
    if (a[1] < 0.12f) return base
    val delta = a[0] - LavenderHue
    fun Color.t(): Color { val x = hsl(this); return fromHsl((x[0] + delta + 360f) % 360f, x[1], x[2], alpha) }
    return base.copy(
        primary = base.primary.t(), onPrimary = base.onPrimary.t(), primaryContainer = base.primaryContainer.t(),
        onPrimaryContainer = base.onPrimaryContainer.t(), inversePrimary = base.inversePrimary.t(),
        secondary = base.secondary.t(), onSecondary = base.onSecondary.t(), secondaryContainer = base.secondaryContainer.t(),
        onSecondaryContainer = base.onSecondaryContainer.t(),
        tertiary = base.tertiary.t(), onTertiary = base.onTertiary.t(), tertiaryContainer = base.tertiaryContainer.t(),
        onTertiaryContainer = base.onTertiaryContainer.t(),
        background = base.background.t(), onBackground = base.onBackground.t(), surface = base.surface.t(), onSurface = base.onSurface.t(),
        surfaceVariant = base.surfaceVariant.t(), onSurfaceVariant = base.onSurfaceVariant.t(), surfaceTint = base.surfaceTint.t(),
        inverseSurface = base.inverseSurface.t(), inverseOnSurface = base.inverseOnSurface.t(),
        outline = base.outline.t(), outlineVariant = base.outlineVariant.t(),
        surfaceBright = base.surfaceBright.t(), surfaceDim = base.surfaceDim.t(),
        surfaceContainerLowest = base.surfaceContainerLowest.t(), surfaceContainerLow = base.surfaceContainerLow.t(),
        surfaceContainer = base.surfaceContainer.t(), surfaceContainerHigh = base.surfaceContainerHigh.t(),
        surfaceContainerHighest = base.surfaceContainerHighest.t(),
    )
}

/** The light scheme new layers and library pieces take their colours from: wallpaper/accent when that's on, else lavender. */
@Composable
fun designScheme(dynamic: Boolean): ColorScheme =
    (if (dynamic) app.maket.platform.dynamicColorScheme(false) else null) ?: LavenderLight

/** A floating group of buttons over the canvas: a full pill in Expressive, a large (16 dp) rounded box in Material 3. */
@Composable @androidx.compose.runtime.ReadOnlyComposable
fun floatingBarShape(): androidx.compose.ui.graphics.Shape =
    if (LocalExpressive.current) androidx.compose.foundation.shape.CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(16.dp)

/** A floating card over the canvas: extra-large corners in Expressive, the M3 card's medium (12 dp) in Material 3. */
@Composable @androidx.compose.runtime.ReadOnlyComposable
fun floatingCardShape(): androidx.compose.ui.graphics.Shape =
    if (LocalExpressive.current) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.medium

/**
 * A card. Expressive: a tonal container with the caller's roomy corners. Material 3: a filled card — surface
 * container high, the medium (12 dp) corners, no shadow.
 */
@Composable
fun androidx.compose.ui.Modifier.card(
    expressiveShape: androidx.compose.ui.graphics.Shape,
    expressiveColor: Color,
    color: Color? = null,
): androidx.compose.ui.Modifier {
    val e = LocalExpressive.current
    val c = MaterialTheme.colorScheme
    val shape = if (e) expressiveShape else MaterialTheme.shapes.medium
    return this.clip(shape).background(color ?: if (e) expressiveColor else fillColor())
}

/** Rounded corners that follow the design: [expressive] in M3 Expressive, the M3 token [m3] (a card's 12 dp) otherwise. */
@Composable @androidx.compose.runtime.ReadOnlyComposable
fun rounded(expressive: androidx.compose.ui.unit.Dp, m3: androidx.compose.ui.unit.Dp = 12.dp): androidx.compose.ui.graphics.Shape =
    androidx.compose.foundation.shape.RoundedCornerShape(if (LocalExpressive.current) expressive else m3)

/**
 * A row of a list. Expressive: a segment of a grouped list (big corners at the group's ends, small between) on its
 * container tone. Material 3: a plain list row on the page — no container; only a chosen row takes [selected].
 */
@Composable
fun androidx.compose.ui.Modifier.listSegment(first: Boolean, last: Boolean, color: Color, selected: Color? = null): androidx.compose.ui.Modifier {
    if (!LocalExpressive.current) return this.background(selected ?: Color.Transparent)
    val big = 24.dp
    val small = 6.dp
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = if (first) big else small, topEnd = if (first) big else small,
        bottomStart = if (last) big else small, bottomEnd = if (last) big else small,
    )
    return this.clip(shape).background(selected ?: color)
}

/**
 * A full-width tappable row that opens something (a picker, a sheet). Expressive: a tonal box with [expressive]
 * corners. Material 3: a filled row (surface container high, 12 dp).
 */
@Composable
fun androidx.compose.ui.Modifier.openerRow(expressive: androidx.compose.ui.unit.Dp = 16.dp): androidx.compose.ui.Modifier {
    val c = MaterialTheme.colorScheme
    return if (LocalExpressive.current) this.clip(androidx.compose.foundation.shape.RoundedCornerShape(expressive)).background(c.surfaceContainerHighest)
    else this.clip(MaterialTheme.shapes.medium).background(fillColor())
}
