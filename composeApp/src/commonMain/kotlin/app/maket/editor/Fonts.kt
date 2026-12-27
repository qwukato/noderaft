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

/** Where a family in the app folder came from: a file the user added, Google Fonts, or an open font fetched to stand in for Apple's. */
enum class FontSource { FILE, GOOGLE, STAND_IN }

/**
 * Fonts the user added (from .ttf / .otf files, .zip archives or Google Fonts).
 * Stored in the app folder as fonts/<Family>/<weight>[i].ttf (a variable font: var[i].ttf), so every file can use them.
 * Every added font is a family of its own: it never goes into another one's folder or takes its place.
 */
object FontRegistry {
    private val dir get() = appDataDir() + "/fonts"
    private val families = HashMap<String, FontFamily>()
    /** Family names: the user's own files first, the newest on top, then the downloaded ones; observable. */
    val names = mutableStateListOf<String>()
    /** Bumps whenever a family changes, so text gets re-measured. */
    val version = mutableStateOf(0)
    private var loaded = false
    private val origins = HashMap<String, Pair<FontSource, Long>>()

    /** Open fonts standing in for Apple's lie beside the user's under a name of their own ("~Inter"), and out of the lists. */
    const val HIDDEN = "~"

    fun ensure() {
        if (loaded) return
        loaded = true
        val all = listFileNames(dir).filter { !it.endsWith(".txt") }.sorted()
        all.forEach { fam -> loadFamily(fam) }
        if (app.maket.platform.readTextFile("$dir/healed.txt") == null && all.isNotEmpty()) {
            all.filter { !it.startsWith(HIDDEN) }.forEach { runCatching { sortOut(it) } }
            runCatching { app.maket.platform.writeTextFile("$dir/healed.txt", "1") }
        }
        order()
    }

    private val weightMap = HashMap<String, List<Int>>()

    fun source(name: String): FontSource = origins[name]?.first ?: FontSource.FILE

    private fun setOrigin(fam: String, source: FontSource) {
        // (two added in the same moment still have an order)
        val at = maxOf(app.maket.platform.nowMillis(), (origins.values.maxOfOrNull { it.second } ?: 0L) + 1)
        origins[fam] = source to at
        runCatching { app.maket.platform.writeTextFile("$dir/$fam/origin.txt", "${source.name} $at") }
    }

    /** The user's own files on top, the newest first; the downloaded ones after them by name. */
    private fun order() {
        val want = names.filter { !it.startsWith(HIDDEN) }.sortedWith(compareBy<String> { source(it) != FontSource.FILE }.thenBy { if (source(it) == FontSource.FILE) -(origins[it]?.second ?: 0L) else 0L }.thenBy { it.lowercase() })
        if (want != names.toList()) { names.clear(); names.addAll(want) }
    }

    /** Removes a family and its files. */
    fun remove(name: String) {
        ensure()
        val path = "$dir/$name"
        listFileNames(path).forEach { app.maket.platform.deleteFile("$path/$it") }
        app.maket.platform.deleteFile(path)
        families.remove(name)
        weightMap.remove(name)
        origins.remove(name)
        names.remove(name)
        IosFonts.forget(name)
        version.value++
    }

    /** Upright weights a downloaded/imported family really has (Figma shows only these). */
    fun weights(name: String?): List<Int>? {
        if (name == null) return null
        ensure()
        return weightMap[name] ?: (if (name == ONE_FONT) listOf(400, 500, 600, 700) else null) ?: IosFonts.resolve(name, 17f, ::has)?.let { weightMap[it] }
    }

    /** Whether the family's files are here (not an iOS name standing for another family). */
    fun has(name: String): Boolean { ensure(); return families.containsKey(name) }

    /** Enough of a family to set a whole interface in: a regular and a bold (one lone style isn't). */
    fun isWhole(name: String): Boolean = has(name) && weightMap[name].orEmpty().let { w -> w.any { it in 300..500 } && w.any { it >= 600 } }

    /**
     * The family for a layer. iOS names ("SF Pro", "SF Mono"…) resolve to Apple's files when they were added
     * (Text below 20 pt, Display from 20 pt, as iOS does), else to the open font standing in for them.
     */
    fun family(name: String?, size: Float = 17f): FontFamily? {
        if (name == null) return null
        ensure()
        // One UI Sans isn't free to ship: the file you added, else the open face made to its measure
        if (name == ONE_FONT) return families[name] ?: families["SamsungOneUI"] ?: app.maket.platform.oneFontFamily()
        if (IosFonts.face(name) == null) families[name]?.let { return it }
        return IosFonts.resolve(name, size, ::has)?.let { families[it] } ?: families[name]
    }

    private fun loadFamily(fam: String) {
        val files = listFileNames("$dir/$fam").filter { it.endsWith(".ttf") || it.endsWith(".otf") }
        val weights = HashSet<Int>()
        val fonts = files.flatMap { f ->
            val bytes = readBinaryFile("$dir/$fam/$f") ?: return@flatMap emptyList()
            val stem = f.substringBeforeLast('.')
            val italic = stem.endsWith("i")
            // (the contents are in the key: another file under the same name is another font for every cache on the way)
            val key = "$fam-$stem-${bytes.contentHashCode().toUInt().toString(16)}"
            if (stem.startsWith("var")) {
                val range = FontFile.read(bytes)?.variable ?: 400..400
                val steps = (100..900 step 100).filter { it in range }.ifEmpty { listOf(400) }
                if (!italic) weights += steps
                steps.mapNotNull { w -> fontFromBytes(key, bytes, w, italic, variable = true) }
            } else {
                val w = stem.removeSuffix("i").toIntOrNull() ?: 400
                if (!italic) weights += w
                listOfNotNull(fontFromBytes(key, bytes, w, italic))
            }
        }
        if (fonts.isEmpty()) return
        origins[fam] = app.maket.platform.readTextFile("$dir/$fam/origin.txt")?.trim()?.split(' ')?.let { o ->
            FontSource.entries.firstOrNull { it.name == o[0] }?.let { it to (o.getOrNull(1)?.toLongOrNull() ?: 0L) }
        } ?: guessOrigin(fam, files)
        weightMap[fam] = weights.sorted().ifEmpty { listOf(400) }
        families[fam] = FontFamily(fonts)
        if (fam !in names && !fam.startsWith(HIDDEN)) names += fam
        version.value++
    }

    /** Families from before origins were written down: several weights of a known Google family came from there. */
    private fun guessOrigin(fam: String, files: List<String>): Pair<FontSource, Long> =
        (if (files.size >= 4 && (fam in PopularGoogleFonts || IosFonts.faces.any { it.standIn == fam })) FontSource.GOOGLE else FontSource.FILE) to 0L

    /**
     * Earlier versions named a font by its file and put it into the folder of that name — over whatever was there. A file
     * that calls itself something else than the rest of its folder goes out into a family of its own.
     */
    private fun sortOut(fam: String) {
        fun bare(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val files = listFileNames("$dir/$fam").filter { it.endsWith(".ttf") || it.endsWith(".otf") }
        if (files.size < 2) return
        val said = files.mapNotNull { f -> readBinaryFile("$dir/$fam/$f")?.let { b -> FontFile.read(b)?.let { Triple(f, it, b) } } }
        val main = bare(fam)
        fun belongs(i: FontInfo) = bare(i.family).let { main in it || it in main }
        if (said.none { belongs(it.second) }) return
        val strangers = said.filter { !belongs(it.second) }
        if (strangers.isEmpty()) return
        strangers.forEach { (f, _, _) -> app.maket.platform.deleteFile("$dir/$fam/$f") }
        families.remove(fam); weightMap.remove(fam); names.remove(fam)
        loadFamily(fam)
        strangers.forEach { (_, _, b) -> addFile("", b)?.let { loadFamily(it) } }
    }

    /** Guesses weight and italic from a file name such as "Inter-SemiBoldItalic.ttf". */
    fun styleFromName(file: String): Pair<Int, Boolean> {
        val stem = file.substringAfterLast('/').substringBeforeLast('.')
        // Apple's files carry the size in the name ("NewYorkMedium-Bold"): only the part after the last dash is the style
        val n = (if (IosFonts.appleFamily(stem) != null && '-' in stem) stem.substringAfterLast('-') else stem).lowercase().replace("-", "").replace("_", "").replace(" ", "")
        return (FontFile.weightOf(n) ?: Regex("(\\d{3})").find(n)?.value?.toIntOrNull()?.takeIf { it in 100..900 } ?: 400) to ("italic" in n || n.endsWith("it"))
    }

    /** Family name from a file name: "Inter-Bold.ttf" → "Inter". */
    fun familyFromName(file: String): String {
        val base = file.substringAfterLast('/').substringBeforeLast('.')
        IosFonts.appleFamily(base)?.let { return it }
        val cut = base.split('-', '_').first().replace(Regex("\\[.*]"), "")
        return cut.ifBlank { base }.replace(Regex("([a-z])([A-Z])"), "$1 $2").trim()
    }

    /** A family's name as a folder's name (letters of any language are letters). */
    private fun safe(fam: String) = fam.filter { it.isLetterOrDigit() || it in " ._-~" }.trim().trimStart('~', '.').take(80).ifBlank { "Font" }

    private fun store(fam: String, weight: Int, italic: Boolean, bytes: ByteArray) =
        writeBinaryFile("$dir/$fam/$weight${if (italic) "i" else ""}.ttf", bytes)

    /**
     * Puts one font file into its family — the one its own names say — and returns that family. Styles of one family added
     * one after another come together; anything that would land on another font (a downloaded one, or the same style with
     * different contents) starts a family beside it: "Name 2".
     */
    private fun addFile(fileName: String, bytes: ByteArray): String? {
        val info = FontFile.read(bytes)
        if (info == null && !FontFile.isFont(bytes)) return null
        val said = info?.family ?: familyFromName(fileName)
        val base = safe(IosFonts.appleFamily(said) ?: said)
        val (w, italic) = info?.let { it.weight to it.italic } ?: styleFromName(fileName)
        val file = (if (info?.variable != null) "var" else "$w") + if (italic) "i" else ""
        var fam = base
        var n = 2
        while (true) {
            val there = listFileNames("$dir/$fam").filter { it.endsWith(".ttf") || it.endsWith(".otf") }
            if (there.isEmpty()) break
            val same = there.firstOrNull { it.substringBeforeLast('.') == file }
            if (same != null && readBinaryFile("$dir/$fam/$same")?.contentEquals(bytes) == true) break
            if (same == null && source(fam) == FontSource.FILE && there.any { it.startsWith("var") } == (info?.variable != null)) break
            fam = "$base ${n++}"
        }
        writeBinaryFile("$dir/$fam/$file.ttf", bytes)
        setOrigin(fam, FontSource.FILE)
        return fam
    }

    /** Adds a .ttf/.otf or every font inside a .zip. Returns the families added. */
    fun import(fileName: String, bytes: ByteArray): List<String> {
        ensure()
        val zip = fileName.lowercase().endsWith(".zip") || bytes.size > 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val entries = if (zip) unzip(bytes) else listOf(fileName to bytes)
        val added = linkedSetOf<String>()
        entries.filter { (n, b) -> FontFile.isFont(b) && !n.contains("__MACOSX") }.forEach { (n, b) -> addFile(n, b)?.let { added += it } }
        added.forEach { loadFamily(it) }
        order()
        return added.toList()
    }

    /**
     * Downloads a Google Fonts family (regular, medium, semibold, bold and italics when available).
     * Uses the CSS API, which serves plain TrueType files to simple clients.
     */
    suspend fun downloadGoogleFont(family: String, standIn: Boolean = false): Boolean = kotlinx.coroutines.coroutineScope {
        val name = family.trim()
        val folder = if (standIn) HIDDEN + safe(name) else safe(name)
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
                store(folder, w, italic, bytes)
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
                store(folder, 400, false, bytes)
                any = true
            }
        }
        if (any) { setOrigin(folder, if (standIn) FontSource.STAND_IN else FontSource.GOOGLE); loadFamily(folder); order() }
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

    /** What the user chose for a face: true — the files added, false — the open font; none — by themselves. */
    private val chosen = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    private var read = false
    private val file get() = appDataDir() + "/fonts/ios.txt"

    private fun choices(): Map<String, Boolean> {
        if (!read) {
            read = true
            app.maket.platform.readTextFile(file)?.lines()?.forEach { l -> val (n, v) = l.split('=').takeIf { it.size == 2 } ?: return@forEach; chosen[n] = v == "own" }
        }
        return chosen
    }

    /** Whether iOS texts in [f] are drawn with the files added: as chosen, else when they make a whole family. */
    fun usesOwn(f: Face): Boolean = hasApple(f) && (choices()[f.name] ?: f.apple.any { FontRegistry.isWhole(it) })

    /** Draws [f] with the files added ([own]) or with the open font. */
    fun choose(f: Face, own: Boolean) {
        choices(); chosen[f.name] = own
        save()
        FontRegistry.version.value++
    }

    /** The last of the files for a face is gone: what was chosen for it too. */
    internal fun forget(family: String) {
        val f = faces.firstOrNull { family in it.apple } ?: return
        if (hasApple(f) || choices()[f.name] == null) return
        chosen.remove(f.name)
        save()
    }

    private fun save() { runCatching { app.maket.platform.writeTextFile(file, chosen.entries.joinToString("\n") { "${it.key}=${if (it.value) "own" else "open"}" }) } }

    private fun Face.open(has: (String) -> Boolean): String? = (FontRegistry.HIDDEN + standIn).takeIf(has) ?: standIn.takeIf { has(it) && FontRegistry.isWhole(it) }

    /** The family a layer set to an iOS font is drawn with (null: nothing usable is here yet). */
    fun resolve(name: String, size: Float, has: (String) -> Boolean): String? {
        val f = face(name) ?: return null
        val order = if (f.apple.size > 1 && size >= 20f) listOf(f.apple[1], f.apple[0]) + f.apple.drop(2) else f.apple
        val own = order.firstOrNull { has(it) && FontRegistry.isWhole(it) } ?: order.firstOrNull(has)
        return if (own != null && usesOwn(f)) own else f.open(has) ?: own
    }

    /** Whether Apple's own files for [f] were added. */
    fun hasApple(f: Face): Boolean = f.apple.any { FontRegistry.has(it) }

    /** Whether the open font for [f] is here. */
    fun hasStandIn(f: Face): Boolean = f.open(FontRegistry::has) != null

    /** Downloads the open stand-in for [f] when nothing whole is here to draw it with. */
    suspend fun ensure(f: Face = faces[0]): Boolean {
        if (usesOwn(f) || hasStandIn(f)) return true
        return FontRegistry.downloadGoogleFont(f.standIn, standIn = true)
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
