// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import app.maket.ui.tr
import kotlin.math.max

/** One coloured icon of One UI's Settings: a white glyph on a soft square or a circle, in a 28 dp box. */
class OneIcon(val key: String, private val en: String, private val ru: String, val color: Long, private val ground: String, private val glyph: String) {
    val title: String get() = tr(en, ru)
    fun matches(q: String) = q in key || q in en.lowercase() || q in ru.lowercase()
    /** Fills the box to its edges (the soft square of the others keeps 3 dp free). */
    val wide get() = ground != "s"
    val glyphPath: Path by lazy { PathParser().parsePathString(glyph).toPath() }
    val backPath: Path by lazy {
        when (ground) {
            "s" -> OneIcons.squircle
            "b" -> PathParser().parsePathString(ONE_SQUIRCLE_BIG).toPath()
            else -> Path().apply { val r = if (ground == "c") 14f else 13.6f; addOval(androidx.compose.ui.geometry.Rect(14f - r, 14f - r, 14f + r, 14f + r)) }
        }
    }

    /** The glyph alone, one colour, filling a 24 dp icon the way the other icons do. */
    val vector: ImageVector by lazy {
        val b = glyphPath.getBounds()
        val k = 20f / max(b.width, b.height).coerceAtLeast(1f)
        val dx = 12f - (b.left + b.right) / 2f * k
        val dy = 12f - (b.top + b.bottom) / 2f * k
        // Every coordinate in the data is an absolute x, y pair
        var x = true
        val d = Regex("-?\\d+(\\.\\d+)?").replace(glyph) { m -> val r = m.value.toFloat() * k + if (x) dx else dy; x = !x; r.toString() }
        ImageVector.Builder(key, 24.dp, 24.dp, 24f, 24f).addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black)).build()
    }
}

/** The coloured icons of Settings; a component names one "one:key". */
object OneIcons {
    const val PREFIX = "one:"
    val all: List<OneIcon> by lazy { OneIconData.map { OneIcon(it[0], it[1], it[2], 0xFF000000L or it[3].toLong(16), it[4], it[5]) } }
    private val byKey by lazy { all.associateBy { it.key } }
    internal val squircle: Path by lazy { PathParser().parsePathString(ONE_SQUIRCLE).toPath() }

    fun byName(name: String?): OneIcon? = if (name != null && name.startsWith(PREFIX)) byKey[name.removePrefix(PREFIX)] else null
    fun vector(key: String): ImageVector? = byKey[key]?.vector

    /** Samsung's own icon for a setting that older files name by a plain icon. */
    private val stand = mapOf(
        "Wifi" to "wifi", "Bluetooth" to "network", "Speaker" to "sounds", "Notifications" to "notifications", "WbSunny" to "display", "BatteryFull" to "battery",
        "Lock" to "lock", "Apps" to "apps", "Settings" to "general", "Person" to "privacy", "Home" to "home", "ph:map-pin" to "location",
    )
    fun forRow(name: String?): OneIcon? = byName(name) ?: stand[name]?.let { byKey[it] }
}

/** Filled signs of the kit that One UI draws in its own way. */
internal val oneSigns = mapOf("Wifi" to "wifi-round", "Speaker" to "sounds", "WbSunny" to "display", "Settings" to "general", "BatteryFull" to "battery", "Lock" to "padlock", "ph:map-pin" to "location")

private fun Path.scaled(k: Float): Path = Path().also { it.addPath(this); it.transform(Matrix().apply { scale(k, k) }) }

/** A coloured icon [size] wide: the real artwork, or (for any other icon) its glyph on the same soft square. */
internal fun B.oSettingsIcon(name: String?, parent: String?, size: Float, other: Long): String {
    val ic = OneIcons.forRow(name)
    // Circles fill their box, so they are drawn a little smaller to weigh the same
    val s = if (ic?.wide == true) size * 0.86f else size
    val f = frame("Icon", 0f, 0f, size, size, parent)
    val o = (size - s) / 2f
    val k = s / 28f
    if (ic != null) {
        path("Ground", o, o, f, ic.backPath.scaled(k), fill = ic.color)
        path("Glyph", o, o, f, ic.glyphPath.scaled(k), fill = 0xFFFFFFFFL)
    } else {
        path("Ground", 0f, 0f, f, OneIcons.squircle.scaled(k), fill = other)
        oIcon(name, f, 0xFFFFFFFFL, size * 0.5f, x = size * 0.25f, y = size * 0.25f, filled = true)
    }
    return f
}

val OneSettingsIcon = oui(
    "oui-seticon", { tr("One UI settings icon", "Иконка настроек One UI") },
    listOf(IconProp("icon", { tr("Icon", "Иконка") }), NumberProp("size", { tr("Size", "Размер") }, 16f, 200f)), mapOf("icon" to "one:wifi", "size" to "56"),
) { v ->
    val d = listOfNotNull(v["_w"]?.toFloatOrNull(), v["_h"]?.toFloatOrNull()).minOrNull()?.coerceAtLeast(12f) ?: v.onum("size", 56f)
    val f = frame(tr("Settings icon", "Иконка настроек"), 0f, 0f, d, d)
    oSettingsIcon(v["icon"], f, d, v.oui().accent)
}

/** The icon as it is drawn, for pickers and settings. */
@Composable
internal fun OneIconArt(icon: OneIcon, modifier: Modifier) {
    Canvas(modifier) {
        val k = size.width / 28f
        scale(k, k, Offset.Zero) { drawPath(icon.backPath, Color(icon.color.toInt())); drawPath(icon.glyphPath, Color.White) }
    }
}
