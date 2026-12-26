// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import app.maket.platform.appDataDir
import app.maket.platform.httpGet
import app.maket.platform.readTextFile
import app.maket.platform.writeTextFile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Every Material Symbol (3000+), fetched from Google on demand and cached on the device.
 * Paths come back normalised to a 24 × 24 box.
 */
object MaterialSymbols {
    val names = mutableStateListOf<String>()
    var state by mutableStateOf(0) // 0 idle, 1 loading, 2 ready, 3 failed
    private val cache = HashMap<String, Path>()
    private val misses = HashSet<String>()
    private val lock = Mutex()
    private val dir get() = appDataDir() + "/symbols"

    val styles = listOf("outlined", "rounded", "sharp")

    suspend fun loadNames() {
        if (state == 1 || state == 2) return
        state = 1
        // Names ordered by popularity, like fonts.google.com/icons (home, search, settings… first, not "10k", "10mp")
        val cached = readTextFile("$dir/names-v3.txt")
        val list: List<String> = cached?.lines()?.filter { it.isNotBlank() } ?: run {
            val names = listOf(
                "https://raw.githubusercontent.com/google/material-design-icons/master/variablefont/MaterialSymbolsOutlined%5BFILL%2CGRAD%2Copsz%2Cwght%5D.codepoints",
                "https://raw.githubusercontent.com/google/material-design-icons/master/font/MaterialIconsOutlined-Regular.codepoints",
            ).firstNotNullOfOrNull { httpGet(it)?.decodeToString() }?.let { text ->
                val all = text.lineSequence().mapNotNull { it.trim().split(' ').firstOrNull()?.takeIf { n -> n.isNotBlank() } }.distinct().toList()
                // No popularity data: everyday icons first, then the rest alphabetically
                val common = BundledIcons.map { it.name.toSnake() }.filter { it in all }
                val cs = common.toSet()
                common + all.filter { it !in cs && !it.first().isDigit() } + all.filter { it.first().isDigit() }
            }
            if (names == null) {
                state = 3
                return
            }
            runCatching { writeTextFile("$dir/names-v3.txt", names.joinToString("\n")) }
            names
        }
        names.clear()
        names.addAll(list)
        state = 2
    }

    private fun key(name: String, style: Int, fill: Boolean) = "${styles[style]}/$name${if (fill) "_fill1" else ""}"

    /** The symbol as a path in a 24 × 24 box, or null when it can't be loaded. */
    suspend fun path(name: String, style: Int, fill: Boolean): Path? {
        val k = key(name, style, fill)
        lock.withLock { cache[k]?.let { return it }; if (k in misses) return null }
        val file = "$dir/$k.svg"
        val svg = readTextFile(file) ?: run {
            val st = "materialsymbols${styles[style]}"
            val f = if (fill) "_fill1" else ""
            val urls = listOf(
                "https://fonts.gstatic.com/s/i/short-term/release/$st/$name/${if (fill) "fill1" else "default"}/24px.svg",
                "https://raw.githubusercontent.com/google/material-design-icons/master/symbols/web/$name/$st/$name${f}_24px.svg",
            )
            urls.firstNotNullOfOrNull { u -> httpGet(u)?.decodeToString()?.takeIf { "<svg" in it } }?.also { runCatching { writeTextFile(file, it) } }
        }
        val p = svg?.let { parseSvg(it) }
        lock.withLock { if (p != null) cache[k] = p else misses += k }
        return p
    }

    /** Reads the viewBox and every path of a simple icon SVG. */
    fun parseSvg(svg: String): Path? {
        val vb = Regex("viewBox=\"([-\\d.\\s,]+)\"").find(svg)?.groupValues?.get(1)
            ?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }
        val (vx, vy, vw) = if (vb != null && vb.size == 4) Triple(vb[0], vb[1], vb[2]) else Triple(0f, 0f, 24f)
        val ds = Regex("\\sd=\"([^\"]+)\"").findAll(svg).map { it.groupValues[1] }.toList()
        if (ds.isEmpty()) return null
        val out = Path()
        ds.forEach { d -> runCatching { out.addPath(PathParser().parsePathString(d).toPath()) } }
        val k = 24f / vw
        val m = Matrix().apply {
            scale(k, k)
            translate(-vx, -vy)
        }
        out.transform(m)
        return out
    }
}

internal fun String.toSnake(): String = buildString {
    this@toSnake.forEachIndexed { i, c ->
        if (c.isUpperCase() && i > 0) append('_')
        append(c.lowercaseChar())
    }
}
