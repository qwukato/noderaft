// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import app.maket.ui.components.backPage
import app.maket.ui.components.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import app.maket.ui.components.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ---------- Syntax colours ---------- */

class CodePalette(
    val tag: Color, val attr: Color, val str: Color, val num: Color,
    val comment: Color, val prop: Color, val selector: Color, val punct: Color,
)

@Composable
fun rememberCodePalette(): CodePalette {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.4f
    return remember(c, dark) {
        CodePalette(
            tag = c.primary,
            attr = c.tertiary,
            str = if (dark) Color(0xFF9CD8A4) else Color(0xFF2E7D45),
            num = if (dark) Color(0xFFFFB878) else Color(0xFFA35100),
            comment = c.outline,
            prop = c.primary,
            selector = c.tertiary,
            punct = c.onSurfaceVariant,
        )
    }
}

private fun AnnotatedString.Builder.paint(re: Regex, text: String, range: IntRange, style: SpanStyle, group: Int = 0) {
    re.findAll(text.substring(range.first, range.last + 1)).forEach { m ->
        val g = m.groups[group] ?: return@forEach
        addStyle(style, range.first + g.range.first, range.first + g.range.last + 1)
    }
}

private val RE_CSS_COMMENT = Regex("/\\*[\\s\\S]*?\\*/")
private val RE_CSS_SELECTOR = Regex("(^|[}\\n])\\s*([^{}\\n;]+?)\\s*(?=\\{)")
private val RE_CSS_PROP = Regex("([a-zA-Z-]+)\\s*(?=:[^:{}]*[;}\\n])")
private val RE_CSS_NUM = Regex("(?<![\\w#-])-?\\d*\\.?\\d+(px|%|deg|em|rem|vh|vw|s|ms|fr)?")
private val RE_CSS_HEX = Regex("#[0-9a-fA-F]{3,8}\\b")
private val RE_STR = Regex("\"[^\"\\n]*\"|'[^'\\n]*'")
private val RE_TAG = Regex("</?([a-zA-Z][\\w-]*)|/?>")
private val RE_ATTR = Regex("\\s([a-zA-Z_:][\\w:.-]*)(?==)")
private val RE_HTML_COMMENT = Regex("<!--[\\s\\S]*?-->")
private val RE_STYLE_BLOCK = Regex("(<style[^>]*>)([\\s\\S]*?)(</style>)", RegexOption.IGNORE_CASE)
private val RE_STYLE_ATTR = Regex("style=\"([^\"]*)\"")
private val RE_TAG_BODY = Regex("<[a-zA-Z!/][^<>]*>")

private fun AnnotatedString.Builder.css(text: String, r: IntRange, p: CodePalette, declsOnly: Boolean = false) {
    if (r.isEmpty()) return
    if (!declsOnly) paint(RE_CSS_SELECTOR, text, r, SpanStyle(color = p.selector), 2)
    paint(RE_CSS_PROP, text, r, SpanStyle(color = p.prop))
    paint(RE_CSS_NUM, text, r, SpanStyle(color = p.num))
    paint(RE_CSS_HEX, text, r, SpanStyle(color = p.num))
    paint(RE_STR, text, r, SpanStyle(color = p.str))
    paint(RE_CSS_COMMENT, text, r, SpanStyle(color = p.comment, fontStyle = FontStyle.Italic))
}

private val JS_WORDS = setOf(
    "async", "await", "break", "case", "catch", "class", "const", "continue", "default", "delete", "do", "else", "export", "extends", "false", "finally", "for", "from", "function", "get", "if", "import", "in",
    "instanceof", "let", "new", "null", "of", "return", "set", "static", "super", "switch", "this", "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "yield",
)

/** JavaScript, read once from start to end: remarks, strings, numbers, words of the language, names that are called. */
private fun AnnotatedString.Builder.js(text: String, r: IntRange, p: CodePalette) {
    val end = r.last + 1; var i = r.first; var before = ' ' // the last sign that isn't a space
    val remark = SpanStyle(color = p.comment, fontStyle = FontStyle.Italic); val word = SpanStyle(color = p.tag, fontWeight = FontWeight.Medium)
    val str = SpanStyle(color = p.str); val num = SpanStyle(color = p.num); val call = SpanStyle(color = p.attr)
    while (i < end) {
        val c = text[i]; val from = i
        when {
            c == '/' && i + 1 < end && text[i + 1] == '/' -> { i = text.indexOf('\n', i).let { if (it < 0 || it > end) end else it }; addStyle(remark, from, i) }
            c == '/' && i + 1 < end && text[i + 1] == '*' -> { i = text.indexOf("*/", i + 2).let { if (it < 0 || it + 2 > end) end else it + 2 }; addStyle(remark, from, i) }
            c == '"' || c == '\'' || c == '`' || c == '/' && before in "(,=:[!&|?{};\n " && i + 1 < end && text[i + 1] != ' ' -> {
                // (a slash where a value may begin opens a regular expression)
                i++; var set = false
                while (i < end && (text[i] != c || set) && (text[i] != '\n' || c == '`')) { if (text[i] == '\\') i++ else if (c == '/') { if (text[i] == '[') set = true else if (text[i] == ']') set = false }; i++ }
                i = (i + 1).coerceAtMost(end); addStyle(str, from, i); before = '"'
            }
            c.isDigit() -> { while (i < end && (text[i].isLetterOrDigit() || text[i] == '.')) i++; addStyle(num, from, i); before = '0' }
            c.isLetter() || c == '_' || c == '$' -> {
                while (i < end && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '$')) i++
                if (before != '.' && text.substring(from, i) in JS_WORDS) { addStyle(word, from, i); before = '(' }
                else { if (i < end && text[i] == '(') addStyle(call, from, i); before = 'a' }
            }
            else -> { if (!c.isWhitespace()) before = c; i++ }
        }
    }
}
private val RE_SCRIPT_BLOCK = Regex("<script[^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)

/** Colours code for the editor: HTML (with the CSS and the scripts inside it), plain CSS or JavaScript. */
fun highlightCode(text: String, html: Boolean, p: CodePalette, script: Boolean = false): AnnotatedString = AnnotatedString.Builder(text).apply {
    if (text.length > 400_000) return@apply
    if (script) { js(text, text.indices, p); return@apply }
    if (!html) { css(text, text.indices, p); return@apply }
    val all = text.indices
    val scripts = RE_SCRIPT_BLOCK.findAll(text).mapNotNull { it.groups[1]?.range }.toList()
    // Only inside tags: tag names, attributes, strings
    RE_TAG_BODY.findAll(text).forEach { t ->
        val r = t.range
        if (scripts.any { r.first in it }) return@forEach
        paint(RE_TAG, text, r, SpanStyle(color = p.tag, fontWeight = FontWeight.Medium))
        paint(RE_ATTR, text, r, SpanStyle(color = p.attr), 1)
        paint(RE_STR, text, r, SpanStyle(color = p.str))
        RE_STYLE_ATTR.find(text.substring(r.first, r.last + 1))?.groups?.get(1)?.let { g ->
            css(text, (r.first + g.range.first)..(r.first + g.range.last), p, declsOnly = true)
        }
    }
    RE_STYLE_BLOCK.findAll(text).forEach { m -> m.groups[2]?.range?.let { css(text, it, p) } }
    scripts.forEach { js(text, it, p) }
    paint(RE_HTML_COMMENT, text, all, SpanStyle(color = p.comment, fontStyle = FontStyle.Italic))
}.toAnnotatedString()

private class Highlight(val html: Boolean, val p: CodePalette, val script: Boolean) : VisualTransformation {
    private var lastIn: String? = null
    private var lastOut: AnnotatedString? = null
    override fun filter(text: AnnotatedString): TransformedText {
        // Re-colour only when the text changed (moving the cursor calls this too)
        val out = if (text.text == lastIn) lastOut!! else highlightCode(text.text, html, p, script).also { lastIn = text.text; lastOut = it }
        return TransformedText(out, OffsetMapping.Identity)
    }
    override fun equals(other: Any?) = other is Highlight && other.html == html && other.script == script && other.p === p
    override fun hashCode() = (html.hashCode() * 31 + script.hashCode()) * 31 + p.hashCode()
}

/* ---------- Undo for the editor ---------- */

class CodeHistory {
    private val undo = ArrayDeque<TextFieldValue>()
    private val redo = ArrayDeque<TextFieldValue>()
    private var lastAt = 0L
    var version by mutableIntStateOf(0)
    val canUndo get() = version >= 0 && undo.isNotEmpty()
    val canRedo get() = version >= 0 && redo.isNotEmpty()

    /** Records [old] before a text change; quick typing merges into one step, a new line starts a new one. */
    fun record(old: TextFieldValue, new: TextFieldValue) {
        if (old.text == new.text) return
        val now = app.maket.platform.nowMillis()
        val brk = new.text.length - old.text.length != 1 || new.text.getOrNull(new.selection.start - 1) == '\n'
        if (undo.isEmpty() || brk || now - lastAt > 900) {
            undo.addLast(old)
            if (undo.size > 300) undo.removeFirst()
        }
        lastAt = now
        redo.clear()
        version++
    }

    fun undo(cur: TextFieldValue): TextFieldValue? = undo.removeLastOrNull()?.also { redo.addLast(cur); lastAt = 0L; version++ }
    fun redo(cur: TextFieldValue): TextFieldValue? = redo.removeLastOrNull()?.also { undo.addLast(cur); lastAt = 0L; version++ }
}

/* ---------- The editing surface ---------- */

/**
 * Code text area: line numbers, syntax colours, current-line highlight, optional wrapping,
 * smart Enter / auto-closing tags, Tab to indent, and the cursor always kept in view.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CodeArea(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    html: Boolean,
    wrap: Boolean,
    history: CodeHistory,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
    /** JavaScript. */
    script: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val palette = rememberCodePalette()
    val tf = remember(html, palette, script) { Highlight(html, palette, script) }
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp, color = colors.onSurface)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val bring = remember { BringIntoViewRequester() }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }
    val gutterW = with(density) { (measurer.measure("0".repeat(lineCount.toString().length.coerceAtLeast(2)), style).size.width + 20.dp.roundToPx()).toDp() }
    val padTop = 12.dp
    val gutterStyle = style.copy(color = colors.onSurfaceVariant.copy(alpha = 0.55f), fontSize = 12.sp)
    val currentStyle = gutterStyle.copy(color = colors.primary)

    // Keep the cursor visible while typing or jumping to a search hit
    LaunchedEffect(value.selection, layout) {
        val l = layout ?: return@LaunchedEffect
        val off = value.selection.end.coerceIn(0, value.text.length)
        val r = runCatching { l.getCursorRect(off) }.getOrNull() ?: return@LaunchedEffect
        bring.bringIntoView(Rect(r.left - 24f, r.top - 24f, r.right + 48f, r.bottom + 48f))
    }

    fun edit(nv: TextFieldValue) {
        val smart = if (nv.text != value.text) smartEdit(value, nv, html) else nv
        if (smart.text != value.text) history.record(value, smart)
        onValueChange(smart)
    }

    Row(modifier.verticalScroll(vScroll)) {
        // Line numbers, aligned to each logical line even when it wraps
        val l = layout
        val curLine = remember(value.text, value.selection) { value.text.substring(0, value.selection.end.coerceIn(0, value.text.length)).count { it == '\n' } }
        Box(
            Modifier.width(gutterW).height(with(density) { ((l?.size?.height ?: 0) ).toDp() } + padTop * 2)
                .drawBehind {
                    if (l == null) return@drawBehind
                    val top = padTop.toPx()
                    val viewTop = vScroll.value - top
                    val viewBottom = vScroll.value + vScroll.viewportSize.toFloat()
                    var start = 0
                    var line = 0
                    val t = value.text
                    while (start <= t.length) {
                        val y = runCatching { l.getLineTop(l.getLineForOffset(start)) }.getOrDefault(0f)
                        if (y > viewBottom) break
                        if (y + 40f >= viewTop) {
                            val res = measurer.measure((line + 1).toString(), if (line == curLine) currentStyle else gutterStyle)
                            drawText(res, topLeft = Offset(size.width - res.size.width - 10.dp.toPx(), top + y + 1f))
                        }
                        val nl = t.indexOf('\n', start)
                        if (nl < 0) break
                        start = nl + 1
                        line++
                    }
                },
        )
        Box(
            Modifier.weight(1f).then(if (wrap) Modifier else Modifier.horizontalScroll(hScroll))
                .drawBehind {
                    // Current line band
                    val ll = layout ?: return@drawBehind
                    val off = value.selection.end.coerceIn(0, value.text.length)
                    val li = runCatching { ll.getLineForOffset(off) }.getOrNull() ?: return@drawBehind
                    val top = padTop.toPx() + ll.getLineTop(li)
                    drawRect(colors.primary.copy(alpha = 0.06f), Offset(0f, top), Size(size.width.coerceAtLeast(ll.size.width.toFloat()), ll.getLineBottom(li) - ll.getLineTop(li)))
                },
        ) {
            BasicTextField(
                value = value,
                onValueChange = ::edit,
                textStyle = style,
                cursorBrush = SolidColor(colors.primary),
                visualTransformation = tf,
                onTextLayout = { layout = it },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii, imeAction = ImeAction.None,
                ),
                keyboardActions = KeyboardActions(),
                modifier = Modifier
                    .then(if (wrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 600.dp))
                    .padding(start = 6.dp, end = 24.dp, top = padTop, bottom = padTop + 160.dp)
                    .bringIntoViewRequester(bring)
                    .focusRequester(focus)
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val mod = e.isCtrlPressed || e.isMetaPressed
                        when {
                            e.key == Key.Tab -> { val nv = indentLines(value, out = e.isShiftPressed); history.record(value, nv); onValueChange(nv); true }
                            mod && e.key == Key.Z && !e.isShiftPressed -> { history.undo(value)?.let(onValueChange); true }
                            mod && (e.key == Key.Y || (e.key == Key.Z && e.isShiftPressed)) -> { history.redo(value)?.let(onValueChange); true }
                            else -> false
                        }
                    },
            )
        }
    }
}

/* ---------- Full-screen page over everything ---------- */

/** A full-screen page that slides up over the app (through the sheet host, so it covers the system bars too). */
@Composable
fun FullScreenPage(visible: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    val ts = remember { MutableTransitionState(false) }
    ts.targetState = visible
    if (!visible && !ts.currentState && ts.isIdle) return
    val host = app.maket.ui.components.LocalSheetHost.current
    val body: @Composable () -> Unit = {
        val pull = app.maket.ui.components.rememberBackPull(visible, onBack)
        val e = app.maket.ui.theme.isExpressive
        // Material 3: the shared-axis X transition (a short slide from the end with a fade-through, emphasized
        // easing). Expressive: the page springs in from the end and grows into place, then shrinks back on leaving.
        val emph = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
        androidx.compose.animation.AnimatedVisibility(
            ts,
            enter = if (e) androidx.compose.animation.slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 380f, visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1))) { it / 4 } +
                androidx.compose.animation.scaleIn(spring(dampingRatio = 0.82f, stiffness = 380f), initialScale = 0.92f) + fadeIn(spring(stiffness = 1600f))
            else androidx.compose.animation.slideInHorizontally(tween(300, easing = emph)) { it / 10 } + fadeIn(tween(210, delayMillis = 90)),
            exit = if (e) androidx.compose.animation.slideOutHorizontally(spring(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1))) { it / 4 } +
                androidx.compose.animation.scaleOut(spring(stiffness = 500f), targetScale = 0.92f) + fadeOut(tween(150))
            else androidx.compose.animation.slideOutHorizontally(tween(250)) { it / 10 } + fadeOut(tween(90)),
        ) {
            Surface(Modifier.fillMaxSize().backPage(pull), color = app.maket.ui.theme.pageColor()) { content() }
        }
    }
    if (host != null) {
        val entry = remember { app.maket.ui.components.SheetEntry().also { it.content = body } }
        SideEffect { entry.content = body }
        DisposableEffect(host) {
            host.entries += entry
            onDispose { host.entries -= entry }
        }
    } else body()
}

/* ---------- The code editor screen ---------- */

/**
 * Dev mode's code editor. For a frame: the page's HTML, edited by hand, with a live preview (side by side on
 * wide screens). For any other layer: its CSS, applied back to the layer as you type.
 */
@Composable
fun CodeEditorScreen(state: EditorState, nodeId: String, html: Boolean, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val node = state.nodeMap[nodeId]
    val initial = remember(nodeId, html) { if (html) state.pageSource(nodeId) else node?.cssSnippet().orEmpty() }
    var value by remember(nodeId, html) { mutableStateOf(TextFieldValue(initial)) }
    val history = remember(nodeId, html) { CodeHistory() }
    val focus = remember { FocusRequester() }
    var wrap by remember { mutableStateOf(true) }
    var view by remember { mutableIntStateOf(0) } // 0 code, 1 preview (narrow screens)
    var wide by remember { mutableStateOf(false) }
    var device by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var snippets by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var previewHtml by remember(nodeId) { mutableStateOf(if (html) state.pageHtml(nodeId, 360) else "") }
    val widths = listOf(360, 820, 1280)

    // Save / apply as you type (debounced), and once more when leaving
    LaunchedEffect(value.text, device) {
        if (html) {
            delay(350)
            if (value.text != state.pageSource(nodeId)) state.setPageSource(nodeId, value.text)
            previewHtml = state.pageHtml(nodeId, widths[device])
        } else if (value.text != initial) {
            delay(450)
            val r = state.applyCss(nodeId, value.text)
            status = when {
                r.applied.isEmpty() && r.ignored.isEmpty() -> null
                r.ignored.isEmpty() -> tr("Applied: ", "Применено: ") + r.applied.joinToString(", ")
                else -> (if (r.applied.isNotEmpty()) tr("Applied: ", "Применено: ") + r.applied.joinToString(", ") + " · " else "") +
                    tr("Code only: ", "Только в коде: ") + r.ignored.joinToString(", ")
            }
        }
    }
    val latest = androidx.compose.runtime.rememberUpdatedState(value.text)
    DisposableEffect(nodeId, html) {
        onDispose {
            val t = latest.value
            if (html) { if (t != state.pageSource(nodeId)) state.setPageSource(nodeId, t) }
            else if (t != initial) state.applyCss(nodeId, t)
        }
    }
    fun close() {
        if (html && value.text != state.pageSource(nodeId)) state.setPageSource(nodeId, value.text)
        onClose()
    }
    fun set(v: TextFieldValue) { if (v.text != value.text) history.record(value, v); value = v }
    fun find(back: Boolean = false) { findNext(value, query, back)?.let { value = value.copy(selection = it) } }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        // Top bar
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            app.maket.ui.components.Tip(tr("Back", "Назад")) { IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад")) } }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(node?.name ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (html) (if (state.pageEdited(nodeId)) tr("HTML · edited by hand", "HTML · изменён вручную") else tr("HTML · from the design", "HTML · из макета"))
                    else tr("CSS · applies to the layer", "CSS · меняет слой"),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1,
                )
            }
            app.maket.ui.components.Tip(tr("Undo", "Отменить")) { IconButton(onClick = { history.undo(value)?.let { value = it } }, enabled = history.canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, tr("Undo", "Отменить")) } }
            app.maket.ui.components.Tip(tr("Redo", "Повторить")) { IconButton(onClick = { history.redo(value)?.let { value = it } }, enabled = history.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, tr("Redo", "Повторить")) } }
            app.maket.ui.components.Tip(tr("Find", "Найти")) { IconButton(onClick = { searching = !searching; if (!searching) query = "" }) { Icon(Icons.Outlined.Search, tr("Find", "Найти")) } }
            Box {
                app.maket.ui.components.Tip(tr("More", "Ещё")) { IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, tr("More", "Ещё")) } }
                DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh) {
                    DropdownMenuItem(
                        text = { Text(tr("Copy all", "Копировать всё")) }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                        onClick = {
                            menu = false
                            clipboard.setText(AnnotatedString(if (html) state.pageHtml(nodeId) else value.text))
                            Haptics.play(Haptic.CONFIRM); state.toast(tr("Copied", "Скопировано"))
                        },
                    )
                    if (html) DropdownMenuItem(
                        text = { Text(tr("Save as .html", "Сохранить .html")) }, leadingIcon = { Icon(Icons.Outlined.Download, null) },
                        onClick = { menu = false; state.setPageSource(nodeId, value.text); state.savePageFile(nodeId) },
                    )
                    DropdownMenuItem(
                        text = { Text(if (wrap) tr("Don’t wrap lines", "Не переносить строки") else tr("Wrap lines", "Переносить строки")) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.WrapText, null) },
                        onClick = { menu = false; wrap = !wrap },
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outlineVariant)
                    DropdownMenuItem(
                        text = { Text(if (html) tr("Back to the design’s code", "Вернуть код из макета") else tr("Reset to the layer’s CSS", "Вернуть CSS слоя")) },
                        leadingIcon = { Icon(Icons.Outlined.RestartAlt, null) },
                        onClick = {
                            menu = false
                            val fresh = if (html) state.htmlFor(nodeId, state.devAdaptive, inlineImages = false) else state.nodeMap[nodeId]?.cssSnippet().orEmpty()
                            set(TextFieldValue(fresh))
                            if (html) state.setPageSource(nodeId, null)
                            state.toast(tr("Undo brings your edits back", "Ваши правки вернёт «Отменить»"))
                        },
                    )
                }
            }
        }
        // Find bar
        androidx.compose.animation.AnimatedVisibility(searching) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val fr = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                Row(
                    Modifier.weight(1f).height(44.dp).clip(CircleShape).background(colors.surfaceContainerHigh).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(tr("Find in code", "Найти в коде"), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        BasicTextField(
                            query, { query = it; findNext(value.copy(selection = TextRange(minOf(value.selection.start, value.selection.end))), it)?.let { r -> value = value.copy(selection = r) } },
                            singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                            keyboardActions = KeyboardActions(onSearch = { find() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(fr),
                        )
                    }
                    if (query.isNotEmpty()) Text("${countMatches(value.text, query)}", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                }
                app.maket.ui.components.Tip(tr("Previous", "Предыдущее")) { IconButton(onClick = { find(back = true) }, enabled = query.isNotEmpty()) { Icon(Icons.Outlined.KeyboardArrowUp, tr("Previous", "Предыдущее")) } }
                app.maket.ui.components.Tip(tr("Next", "Следующее")) { IconButton(onClick = { find() }, enabled = query.isNotEmpty()) { Icon(Icons.Outlined.KeyboardArrowDown, tr("Next", "Следующее")) } }
                app.maket.ui.components.Tip(tr("Close", "Закрыть")) { IconButton(onClick = { searching = false; query = "" }) { Icon(Icons.Outlined.Close, tr("Close", "Закрыть")) } }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val split = html && maxWidth >= 840.dp
            SideEffect { wide = split }
            if (html && !split) {
                Column(Modifier.fillMaxSize()) {
                    app.maket.ui.components.ConnectedToggle(listOf(tr("Code", "Код"), tr("Preview", "Просмотр")), view, { view = it }, Modifier.padding(horizontal = 16.dp), height = 40.dp)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (view == 0) EditorPane(value, ::set, html, wrap, history, focus)
                        else PreviewPane(previewHtml, device, { device = it })
                    }
                }
            } else if (split) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { EditorPane(value, ::set, html, wrap, history, focus) }
                    Box(Modifier.weight(1f).fillMaxHeight()) { PreviewPane(previewHtml, device, { device = it }) }
                }
            } else EditorPane(value, ::set, html, wrap, history, focus)
        }
        status?.takeIf { !html }?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        }
        // Keys a phone keyboard hides, snippets, indent
        if (!(html && view == 1 && !wide)) {
            Box {
                CodeKeys(
                    onKey = { k -> set(insertText(value, k)); runCatching { focus.requestFocus() } },
                    onIndent = { out -> set(indentLines(value, out)) },
                    onSnippets = { snippets = true },
                )
                DropdownMenu(snippets, { snippets = false }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh) {
                    codeSnippets(html).forEach { (label, code) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { snippets = false; set(insertText(value, code)); runCatching { focus.requestFocus() } })
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorPane(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, html: Boolean, wrap: Boolean, history: CodeHistory, focus: FocusRequester) {
    Box(
        Modifier.fillMaxSize().padding(horizontal = 8.dp).clip(app.maket.ui.theme.rounded(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(interactionSource = null, indication = null) { runCatching { focus.requestFocus() } },
    ) {
        CodeArea(value, onChange, html, wrap, history, focus, Modifier.fillMaxSize())
    }
}

@Composable
private fun PreviewPane(html: String, device: Int, onDevice: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        app.maket.ui.components.ConnectedToggle(
            listOf(tr("Phone", "Телефон"), tr("Tablet", "Планшет"), tr("Desktop", "Компьютер")), device, onDevice,
            Modifier.padding(horizontal = 8.dp), height = 36.dp,
        )
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f).clip(app.maket.ui.theme.rounded(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
            app.maket.platform.HtmlPreview(html, Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun CodeKeys(onKey: (String) -> Unit, onIndent: (Boolean) -> Unit, onSnippets: () -> Unit, keys: List<String> = listOf("<", ">", "/", "=", "\"", "{", "}", ":", ";", "#", "(", ")", "-", "px", "%", ".", "'")) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = { Haptics.play(Haptic.TICK); onSnippets() }, shape = CircleShape, color = colors.primaryContainer,
            modifier = Modifier.padding(start = 8.dp).height(40.dp),
        ) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = colors.onPrimaryContainer)
                Spacer(Modifier.width(6.dp))
                Text(tr("Insert", "Вставить"), style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
            }
        }
        // Soft edges instead of keys cut off hard at the sides
        val ls = androidx.compose.foundation.lazy.rememberLazyListState()
        val fs by androidx.compose.animation.core.animateFloatAsState(if (ls.canScrollBackward) 1f else 0f, label = "kfs")
        val fe by androidx.compose.animation.core.animateFloatAsState(if (ls.canScrollForward) 1f else 0f, label = "kfe")
        LazyRow(
            Modifier.weight(1f).fadingEdges(fs, fe, 32.dp), state = ls,
            contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                app.maket.ui.components.ConnectedIcons(listOf(
                    app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.FormatIndentDecrease, tr("Outdent", "Убрать отступ"), onClick = { onIndent(true) }),
                    app.maket.ui.components.ConnectedIcon(Icons.AutoMirrored.Outlined.FormatIndentIncrease, tr("Indent", "Отступ"), onClick = { onIndent(false) }),
                ), height = 40.dp, fill = false, itemWidth = 48.dp)
            }
            items(keys) { k ->
                Box(
                    Modifier.height(40.dp).widthIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh)
                        .clickable { Haptics.play(Haptic.TICK); onKey(k) }.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(k, fontFamily = FontFamily.Monospace, fontSize = 16.sp, color = colors.onSurface) }
            }
        }
    }
}
