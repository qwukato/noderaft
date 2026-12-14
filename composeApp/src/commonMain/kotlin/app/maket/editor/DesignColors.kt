package app.maket.editor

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
    /** Baseline M3 role colour → the same role in the current scheme (empty for plain lavender). */
    var roles: Map<Long, Long> by mutableStateOf(emptyMap())
        private set

    fun update(s: ColorScheme) {
        fun c(x: androidx.compose.ui.graphics.Color) = x.toArgbLong()
        shapeFill = c(s.primary)
        val m = mapOf(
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
        ).filter { (k, v) -> k != v }
        roles = m
    }
}

private fun Long.role(m: Map<Long, Long>): Long {
    // Keep the alpha the library gave it (state layers, scrims): match on the colour part only
    val a = this and 0xFF000000L
    val hit = m[(this and 0xFFFFFFL) or 0xFF000000L] ?: return this
    return (hit and 0xFFFFFFL) or a
}

/** Library pieces in the current scheme's colours. */
fun List<Node>.themed(): List<Node> {
    val m = DesignColors.roles
    if (m.isEmpty()) return this
    // iOS components keep Apple's colours
    if (firstOrNull()?.let { it.libKey?.startsWith("ios-") == true || it.libProps["kit"] == "ios" } == true) return this
    return map { n ->
        n.copy(
            fills = n.fills.map { f -> f.copy(color = f.color.role(m), stops = f.stops.map { s -> s.copy(color = s.color.role(m)) }) },
            strokes = n.strokes.map { s -> s.copy(color = s.color.role(m)) },
        )
    }
}
