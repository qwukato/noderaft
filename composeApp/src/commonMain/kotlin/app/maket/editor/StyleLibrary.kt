// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.SavedStyle
import app.maket.model.Node
import app.maket.ui.tr
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * A preset pack: styles and palettes in one small file (or one line of text), to hand to a friend.
 * Import adds what isn't there yet, so opening the same pack twice changes nothing.
 */
@Serializable
data class PresetPack(
    val format: String = "makeit-presets",
    val version: Int = 1,
    val name: String = "",
    val styles: List<SavedStyle> = emptyList(),
    val palettes: List<UserPalette> = emptyList(),
)

class PackImport(val styles: Int, val palettes: Int) {
    val empty get() = styles == 0 && palettes == 0
    fun describe(): String = when {
        empty -> tr("Nothing new in this pack", "В наборе нет ничего нового")
        else -> listOfNotNull(
            if (styles > 0) tr("$styles styles", "стилей: $styles") else null,
            if (palettes > 0) tr("$palettes palettes", "палитр: $palettes") else null,
        ).joinToString(" · ").replaceFirstChar { it.uppercase() } + tr(" added", " добавлено")
    }
}

/** Styles kept in the app, not in one file: every design can use them. */
object StyleLibrary {
    private val path get() = app.maket.platform.appDataDir() + "/styles.json"
    private val ser = kotlinx.serialization.builtins.ListSerializer(SavedStyle.serializer())
    private var loaded = false
    val styles = androidx.compose.runtime.mutableStateListOf<SavedStyle>()

    fun ensure() {
        if (loaded) return
        loaded = true
        val text = app.maket.platform.readTextFile(path)
        styles.clear()
        text?.let { runCatching { app.maket.data.Repository.json.decodeFromString(ser, it) }.getOrNull() }?.let { styles.addAll(it) }
    }

    private fun save() {
        runCatching { app.maket.platform.writeTextFile(path, app.maket.data.Repository.json.encodeToString(ser, styles.toList())) }
    }

    /** Same look and name already there? */
    private fun has(s: SavedStyle) = styles.any { it.name == s.name && it.look == s.look }

    /** Adds styles that aren't in the library yet; returns how many were new. */
    fun addAll(list: List<SavedStyle>): Int {
        ensure()
        var n = 0
        list.forEach { s -> if (!has(s)) { styles.add(s.copy(id = app.maket.model.newId())); n++ } }
        if (n > 0) save()
        return n
    }

    fun remove(id: String) { styles.removeAll { it.id == id }; save() }
    fun rename(id: String, name: String) {
        val i = styles.indexOfFirst { it.id == id }
        if (i >= 0 && name.isNotBlank()) { styles[i] = styles[i].copy(name = name.trim()); save() }
    }
}

private const val CODE_PREFIX = "nr:"
private const val OLD_PREFIX = "makeit-presets:"

/** Only what a style carries (paint, strokes, effects, corners, type) — no position, points or names. */
fun Node.styleOnly(): Node = Node(
    id = "s", type = type, name = "",
    fills = fills, strokes = strokes, effects = effects, shadow = shadow, opacity = opacity, blend = blend,
    cornerRadius = cornerRadius, cornerRadii = cornerRadii,
    fontSize = fontSize, fontWeight = fontWeight, italic = italic, font = font, fontFamily = fontFamily,
    letterSpacing = letterSpacing, lineHeight = lineHeight, textDecoration = textDecoration, textCase = textCase, textAlign = textAlign,
)

/** The pack trimmed to what matters, so files and codes stay small. */
private fun PresetPack.trimmed() = copy(styles = styles.map { it.copy(id = "", look = it.look.styleOnly()) })

/** The pack as JSON — what the shared file holds. */
fun PresetPack.toJson(): String = app.maket.data.Repository.json.encodeToString(PresetPack.serializer(), trimmed())

/** The pack as one short line of text (compressed), safe to paste into any chat. */
@OptIn(ExperimentalEncodingApi::class)
fun PresetPack.toCode(): String =
    CODE_PREFIX + Base64.UrlSafe.encode(app.maket.platform.deflateBytes(toJson().encodeToByteArray())).trimEnd('=')

/** Reads a pack from a shared file or pasted text (a code, or the JSON itself); null if it isn't one. */
@OptIn(ExperimentalEncodingApi::class)
fun parsePresetPack(text: String): PresetPack? {
    val t = text.trim()
    fun b64(code: String) = runCatching { Base64.UrlSafe.decode(code + "=".repeat((4 - code.length % 4) % 4)) }.getOrNull()
    val json = Regex("(?<![A-Za-z0-9])${Regex.escape(CODE_PREFIX)}([A-Za-z0-9_-]+)").find(t)?.groupValues?.get(1)
        ?.let { b64(it) }?.let { app.maket.platform.inflateBytes(it) }?.decodeToString()
        ?: Regex("${Regex.escape(OLD_PREFIX)}([A-Za-z0-9_-]+)").find(t)?.groupValues?.get(1)?.let { b64(it) }?.decodeToString()
        ?: t.takeIf { it.startsWith("{") }
    return json?.let { runCatching { app.maket.data.Repository.json.decodeFromString(PresetPack.serializer(), it) }.getOrNull() }
        ?.takeIf { it.format == "makeit-presets" }
}

/** Adds a pack's styles and palettes to the app's library. */
fun importPresetPack(p: PresetPack): PackImport {
    val s = StyleLibrary.addAll(p.styles)
    PaletteStore.ensure()
    var pal = 0
    p.palettes.forEach { u ->
        if (PaletteStore.palettes.none { it.name == u.name && it.colors == u.colors }) { PaletteStore.addPalette(u); pal++ }
    }
    return PackImport(s, pal)
}

/** File name for sharing: "Makeit presets.json". */
fun presetFileName(name: String) = (name.ifBlank { "Noderaft presets" }).replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim() + ".json"

/**
 * Share / import controls for preset packs: a connected row — Share (system share sheet, or a saved file on
 * desktop), Import a file, Paste a code. [pack] builds what to share; [onDone] gets a short message.
 */
@androidx.compose.runtime.Composable
fun PresetShareRow(pack: () -> PresetPack, onDone: (String) -> Unit, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    fun take(text: String?) {
        val p = text?.let { parsePresetPack(it) }
        if (p == null) { onDone(tr("This isn’t a Noderaft preset pack", "Это не набор пресетов Noderaft")); return }
        val r = importPresetPack(p)
        app.maket.ui.Haptics.play(if (r.empty) app.maket.ui.Haptic.TICK else app.maket.ui.Haptic.CONFIRM)
        onDone(r.describe())
    }
    app.maket.ui.components.ConnectedIcons(listOf(
        app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.Share, tr("Share", "Поделиться"), onClick = {
            val p = pack()
            if (p.styles.isEmpty() && p.palettes.isEmpty()) { onDone(tr("Save a style or a palette first", "Сначала сохраните стиль или палитру")); return@ConnectedIcon }
            val bytes = p.toJson().encodeToByteArray()
            val name = presetFileName(p.name)
            if (!app.maket.platform.shareFile(name, bytes, "application/json")) {
                // No share sheet (desktop): save the file and put the code on the clipboard too
                val where = app.maket.platform.exportFile(name, bytes, "application/json")
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(p.toCode()))
                onDone(if (where != null) tr("Saved to $where · code copied", "Сохранено: $where · код скопирован") else tr("Code copied", "Код скопирован"))
            }
        }),
        app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.ContentCopy, tr("Copy as code", "Копировать код"), onClick = {
            val p = pack()
            if (p.styles.isEmpty() && p.palettes.isEmpty()) { onDone(tr("Save a style or a palette first", "Сначала сохраните стиль или палитру")); return@ConnectedIcon }
            clipboard.setText(androidx.compose.ui.text.AnnotatedString(p.toCode()))
            app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
            onDone(tr("Code copied — paste it in a chat", "Код скопирован — вставьте его в чат"))
        }),
        app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.FileOpen, tr("Import a file", "Открыть файл"), onClick = {
            scope.launch {
                val f = app.maket.platform.pickAnyFile(listOf("application/json", "text/plain", "application/octet-stream")) ?: return@launch
                take(f.second.decodeToString())
            }
        }),
        app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.ContentPaste, tr("Paste a code", "Вставить код"), onClick = {
            take(clipboard.getText()?.text)
        }),
    ), modifier, height = 48.dp)
}
