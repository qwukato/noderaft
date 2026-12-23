// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.FontKind
import app.maket.model.Node
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import app.maket.platform.appDataDir
import app.maket.platform.fontFromBytes
import app.maket.platform.httpGet
import app.maket.platform.listFileNames
import app.maket.platform.readBinaryFile
import app.maket.platform.unzip
import app.maket.platform.writeBinaryFile
import app.maket.ui.tr
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit

/** The typeface of Samsung's One UI, as layers of that kit name it. */
const val ONE_FONT = "One UI Sans"

/**
 * Fonts the user added (from .ttf / .otf files, .zip archives or Google Fonts).
 * Stored in the app folder as fonts/<Family>/<weight>[i].ttf, so every file can use them.
 */
object FontRegistry {
    private val dir get() = appDataDir() + "/fonts"
    private val families = HashMap<String, FontFamily>()
    /** Family names, in the order they were added; observable. */
    val names = mutableStateListOf<String>()
    /** Bumps whenever a family changes, so text gets re-measured. */
    val version = mutableStateOf(0)
    private var loaded = false

    fun ensure() {
        if (loaded) return
        loaded = true
        listFileNames(dir).sorted().forEach { fam -> loadFamily(fam) }
    }

    private val weightMap = HashMap<String, List<Int>>()

    /** Upright weights a downloaded/imported family really has (Figma shows only these). */
    /** Removes a family and its files. */
    fun remove(name: String) {
        ensure()
        val path = "$dir/$name"
        listFileNames(path).forEach { app.maket.platform.deleteFile("$path/$it") }
        app.maket.platform.deleteFile(path)
        families.remove(name)
        weightMap.remove(name)
        names.remove(name)
        version.value++
    }

    fun weights(name: String?): List<Int>? {
        if (name == null) return null
        ensure()
        return weightMap[name] ?: (if (name == ONE_FONT) listOf(400, 500, 600, 700) else null) ?: IosFonts.resolve(name, 17f, ::has)?.let { weightMap[it] }
    }

    /** Whether the family's files are here (not an iOS name standing for another family). */
    fun has(name: String): Boolean { ensure(); return families.containsKey(name) }

    /**
     * The family for a layer. iOS names ("SF Pro", "SF Mono"…) resolve to Apple's files when they were added
     * (Text below 20 pt, Display from 20 pt, as iOS does), else to the open font standing in for them.
     */
    fun family(name: String?, size: Float = 17f): FontFamily? {
        if (name == null) return null
        ensure()
        // One UI Sans isn't free to ship: the file you added, else the open face made to its measure
        if (name == ONE_FONT) return families[name] ?: families["SamsungOneUI"] ?: app.maket.platform.oneFontFamily()
        return families[name] ?: IosFonts.resolve(name, size, ::has)?.let { families[it] }
    }

    private fun loadFamily(fam: String) {
        val files = listFileNames("$dir/$fam").filter { it.endsWith(".ttf") || it.endsWith(".otf") }
        val fonts = files.mapNotNull { f ->
            val bytes = readBinaryFile("$dir/$fam/$f") ?: return@mapNotNull null
            val stem = f.substringBeforeLast('.')
            val italic = stem.endsWith("i")
            val w = stem.removeSuffix("i").toIntOrNull() ?: 400
            fontFromBytes("$fam-$stem", bytes, w, italic)
        }
        if (fonts.isEmpty()) return
        weightMap[fam] = files.map { it.substringBeforeLast('.') }.filter { !it.endsWith("i") }
            .mapNotNull { it.toIntOrNull() }.distinct().sorted().ifEmpty { listOf(400) }
        families[fam] = FontFamily(fonts)
        if (fam !in names) names += fam
        version.value++
    }

    /** Guesses weight and italic from a file name such as "Inter-SemiBoldItalic.ttf". */
    fun styleFromName(file: String): Pair<Int, Boolean> {
        val stem = file.substringAfterLast('/').substringBeforeLast('.')
        // Apple's files carry the size in the name ("NewYorkMedium-Bold"): only the part after the last dash is the style
        val n = (if (IosFonts.appleFamily(stem) != null && '-' in stem) stem.substringAfterLast('-') else stem).lowercase().replace("-", "").replace("_", "").replace(" ", "")
        val italic = "italic" in n || n.endsWith("it")
        val w = when {
            "thin" in n || "hairline" in n -> 100
            "extralight" in n || "ultralight" in n -> 200
            "light" in n -> 300
            "medium" in n -> 500
            "semibold" in n || "demibold" in n -> 600
            "extrabold" in n || "ultrabold" in n -> 800
            "black" in n || "heavy" in n -> 900
            "bold" in n -> 700
            else -> Regex("(\\d{3})").find(n)?.value?.toIntOrNull() ?: 400
        }
        return w to italic
    }

    /** Family name from a file name: "Inter-Bold.ttf" → "Inter". */
    fun familyFromName(file: String): String {
        val base = file.substringAfterLast('/').substringBeforeLast('.')
        IosFonts.appleFamily(base)?.let { return it }
        val cut = base.split('-', '_').first().replace(Regex("\\[.*]"), "")
        return cut.ifBlank { base }.replace(Regex("([a-z])([A-Z])"), "$1 $2").trim()
    }

    private fun store(fam: String, weight: Int, italic: Boolean, bytes: ByteArray) {
        val safe = fam.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifBlank { "Font" }
        writeBinaryFile("$dir/$safe/$weight${if (italic) "i" else ""}.ttf", bytes)
    }

    /** Adds a .ttf/.otf or every font inside a .zip. Returns the families added. */
    fun import(fileName: String, bytes: ByteArray): List<String> {
        val entries = if (fileName.lowercase().endsWith(".zip")) unzip(bytes) else listOf(fileName to bytes)
        val added = linkedSetOf<String>()
        entries.filter { (n, _) -> n.lowercase().let { it.endsWith(".ttf") || it.endsWith(".otf") } && !n.contains("__MACOSX") }
            .forEach { (n, b) ->
                val fam = familyFromName(n)
                val (w, it) = styleFromName(n)
                store(fam, w, it, b)
                added += fam.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim()
            }
        added.forEach { loadFamily(it) }
        return added.toList()
    }

    /**
     * Downloads a Google Fonts family (regular, medium, semibold, bold and italics when available).
     * Uses the CSS API, which serves plain TrueType files to simple clients.
     */
    suspend fun downloadGoogleFont(family: String): Boolean = kotlinx.coroutines.coroutineScope {
        val name = family.trim()
        val q = name.replace(' ', '+')
        // One request per style: the CSS API rejects the whole request if any listed weight is missing,
        // so asking separately gets every weight the family really has (Thin … Black)
        val styles = (100..900 step 100).map { it to false } + listOf(400 to true, 700 to true)
        val results = styles.map { (w, italic) ->
            async {
                val url = if (italic) "https://fonts.googleapis.com/css2?family=$q:ital,wght@1,$w" else "https://fonts.googleapis.com/css2?family=$q:wght@$w"
                val css = httpGet(url)?.decodeToString() ?: return@async false
                val file = Regex("url\\((https://[^)]+)\\)").find(css)?.groupValues?.get(1) ?: return@async false
                val bytes = httpGet(file) ?: return@async false
                store(name, w, italic, bytes)
                true
            }
        }.awaitAll()
        var any = results.any { it }
        if (!any) {
            // Families with an unusual axis setup: take whatever the plain request gives
            val css = httpGet("https://fonts.googleapis.com/css2?family=$q")?.decodeToString()
            if (css != null) for (b in css.split("@font-face").drop(1)) {
                val url = Regex("url\\((https://[^)]+)\\)").find(b)?.groupValues?.get(1) ?: continue
                val bytes = httpGet(url) ?: continue
                store(name, 400, false, bytes)
                any = true
            }
        }
        if (any) loadFamily(name.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim())
        any
    }

    private val previews = HashMap<String, FontFamily>()
    private val previewGate = kotlinx.coroutines.sync.Semaphore(4)

    fun previewCached(name: String): FontFamily? = family(name) ?: previews[name]

    /**
     * A tiny subset of a Google font containing just the letters of its name, so the list can show
     * every family in its own typeface without downloading whole fonts.
     */
    suspend fun preview(name: String): FontFamily? {
        previewCached(name)?.let { return it }
        return previewGate.withPermit {
            previews[name] ?: run {
                val q = name.trim().replace(' ', '+')
                val text = name.trim().replace(" ", "%20")
                val css = httpGet("https://fonts.googleapis.com/css2?family=$q&text=$text")?.decodeToString() ?: return@run null
                val url = Regex("url\\((https://[^)]+)\\)").find(css)?.groupValues?.get(1) ?: return@run null
                val bytes = httpGet(url) ?: return@run null
                val font = fontFromBytes("preview-$q", bytes, 400, false) ?: return@run null
                FontFamily(font).also { previews[name] = it }
            }
        }
    }
}

/** Popular Google Fonts offered in the font picker (any other family can be typed in). */
val PopularGoogleFonts = listOf(
    "Roboto", "Roboto Flex", "Roboto Serif", "Roboto Mono", "Inter", "Open Sans", "Montserrat", "Lato", "Poppins",
    "Nunito", "Raleway", "Rubik", "Manrope", "Work Sans", "DM Sans", "Outfit", "Plus Jakarta Sans", "Figtree",
    "Space Grotesk", "Sora", "Lexend", "Urbanist", "Onest", "Golos Text", "Unbounded", "Comfortaa", "Exo 2",
    "Playfair Display", "Merriweather", "Lora", "PT Serif", "Noto Serif", "Source Serif 4", "EB Garamond",
    "JetBrains Mono", "Fira Code", "IBM Plex Sans", "IBM Plex Mono", "Noto Sans", "PT Sans", "Ubuntu",
    "Oswald", "Bebas Neue", "Anton", "Pacifico", "Caveat", "Lobster", "Comic Neue", "Press Start 2P",
)

@Suppress("unused")
private fun keep(f: Font) = f

/**
 * Apple's typefaces for iOS designs. Their license doesn't allow shipping them inside another app, so the
 * app uses the files you add (from developer.apple.com/fonts) and, until then, a close open font.
 */
object IosFonts {
    class Face(val name: String, val apple: List<String>, val standIn: String, val about: () -> String)

    val faces = listOf(
        Face("SF Pro", listOf("SF Pro Text", "SF Pro Display", "SF Pro"), "Inter") { tr("System font of iOS: every label, button and title", "Системный шрифт iOS: все подписи, кнопки и заголовки") },
        Face("SF Pro Rounded", listOf("SF Pro Rounded"), "Nunito") { tr("Rounded system font: widgets, Fitness, numbers", "Скруглённый системный: виджеты, «Фитнес», цифры") },
        Face("SF Compact", listOf("SF Compact Text", "SF Compact Display", "SF Compact"), "Inter Tight") { tr("Narrower SF for watchOS", "Узкий SF для watchOS") },
        Face("SF Mono", listOf("SF Mono"), "JetBrains Mono") { tr("Monospaced: code, Terminal", "Моноширинный: код, «Терминал»") },
        Face("New York", listOf("New York"), "Source Serif 4") { tr("Apple's serif: Books, News", "Шрифт с засечками Apple: «Книги», News") },
    )

    fun face(name: String?): Face? = faces.firstOrNull { it.name == name }

    /** The family a layer set to an iOS font is drawn with (null: nothing usable is here yet). */
    fun resolve(name: String, size: Float, has: (String) -> Boolean): String? {
        val f = face(name) ?: return null
        val order = if (f.apple.size > 1 && size >= 20f) listOf(f.apple[1], f.apple[0]) + f.apple.drop(2) else f.apple
        return order.firstOrNull(has) ?: f.standIn.takeIf(has)
    }

    /** Whether Apple's own files for [f] were added. */
    fun hasApple(f: Face): Boolean = f.apple.any { FontRegistry.has(it) }

    /** Downloads the open stand-in for [f] when neither Apple's font nor it is here. */
    suspend fun ensure(f: Face = faces[0]): Boolean {
        if (hasApple(f) || FontRegistry.has(f.standIn)) return true
        return FontRegistry.downloadGoogleFont(f.standIn)
    }

    /** "SF-Pro-Display-Bold" → "SF Pro Display" (Apple's file names), else null. */
    fun appleFamily(stem: String): String? {
        val l = stem.lowercase().replace("_", "-").replace(" ", "-")
        val k = l.replace("-", "")
        return when {
            k.startsWith("sfprodisplay") -> "SF Pro Display"
            k.startsWith("sfprotext") -> "SF Pro Text"
            k.startsWith("sfprorounded") -> "SF Pro Rounded"
            k.startsWith("sfpro") -> "SF Pro"
            k.startsWith("sfcompactdisplay") -> "SF Compact Display"
            k.startsWith("sfcompacttext") -> "SF Compact Text"
            k.startsWith("sfcompactrounded") -> "SF Compact Rounded"
            k.startsWith("sfcompact") -> "SF Compact"
            k.startsWith("sfmono") -> "SF Mono"
            k.startsWith("newyork") -> "New York"
            else -> null
        }
    }
}


/** Weights the layer's font actually supports, so the weight picker never offers a fake one. */
fun Node.availableWeights(): List<Int> = FontRegistry.weights(fontFamily) ?: when (font) {
    FontKind.SANS -> listOf(400, 500, 600, 700)                 // Google Sans, bundled
    FontKind.ROBOTO -> (100..900 step 100).toList()           // Roboto: Thin … Black
    FontKind.SERIF, FontKind.MONO, FontKind.CURSIVE -> listOf(400, 700)
}

fun List<Int>.nearest(w: Int): Int = minByOrNull { kotlin.math.abs(it - w) } ?: w
