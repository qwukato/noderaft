// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import app.maket.data.AppLifecycle
import app.maket.data.AppSettings
import app.maket.data.Repository
import app.maket.editor.EditorScreen
import app.maket.model.Document
import app.maket.model.DocumentMeta
import app.maket.model.createDocument
import app.maket.model.newId
import app.maket.platform.nowMillis
import app.maket.ui.home.HomeScreen
import app.maket.ui.settings.SettingsScreen
import app.maket.ui.theme.MaketTheme
import app.maket.ui.I18n
import app.maket.ui.Haptics
import androidx.compose.ui.input.key.onPreviewKeyEvent
import app.maket.ui.components.followHand
import app.maket.ui.tr
import app.maket.model.Example
import app.maket.editor.withFittedTexts
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.launch

/**
 * Where the app starts, for pictures of it made by the build: words like "editor", "play", "nearby", "settings", "resources",
 * "ru", "dark", "m3". Empty for everyone else.
 */
object StartAt {
    var words: Set<String> = emptySet()
    operator fun contains(w: String) = w in words
    internal fun dress(s: AppSettings): AppSettings = if (words.isEmpty()) s else s.copy(
        language = if ("ru" in this) app.maket.ui.AppLanguage.RU else s.language,
        theme = if ("dark" in this) app.maket.ui.theme.ThemeMode.DARK else s.theme,
        expressiveUi = "m3" !in this,
    )
}

sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    /** [visit]: a design that arrives while it is open opens anew, instead of the old one going on over it. */
    data class Editor(val doc: Document, val visit: Int = 0) : Screen
}

@Composable
fun App() = app.maket.ui.components.WatchTyping { AppBody() }

@Composable
private fun AppBody() {
    remember { app.maket.editor.FontRegistry.ensure(); 0 }
    var settings by remember { mutableStateOf(StartAt.dress(Repository.loadSettings())) }
    val scope = rememberCoroutineScope()
    val switcher = app.maket.ui.rememberThemeSwitcher()
    val updateSettings: (AppSettings) -> Unit = { s ->
        val looks = s.expressiveUi != settings.expressiveUi || s.theme != settings.theme
        if (looks && !switcher.busy) scope.launch {
            // A new design or light/dark: keep a picture of the old look, switch, and reveal the new one over it
            val kept = switcher.capture()
            settings = s
            Repository.saveSettings(s)
            if (kept) switcher.reveal()
        } else {
            settings = s
            scope.launch { Repository.saveSettings(s) }
        }
    }

    I18n.language = settings.language
    Haptics.enabled = settings.haptics

    val baseDensity = androidx.compose.ui.platform.LocalDensity.current
    val scaled = androidx.compose.ui.unit.Density(baseDensity.density * settings.uiScale.coerceIn(0.75f, 1.3f), baseDensity.fontScale)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides scaled) {
    // New layers and library pieces follow the wallpaper / Windows accent when dynamic colour is on
    val designScheme = app.maket.ui.theme.designScheme(settings.dynamicColor)
    // The wallpaper's schemes are read here (a composable call); files that pick "Wallpaper" use them
    val monetLight = app.maket.platform.dynamicColorScheme(false)
    val monetDark = app.maket.platform.dynamicColorScheme(true)
    LaunchedEffect(designScheme, monetLight, monetDark) {
        app.maket.editor.DesignColors.update(designScheme, if (settings.dynamicColor) monetDark else null, monetLight, monetDark)
    }
    app.maket.ui.ThemeSwitchHost(switcher) {
    MaketTheme(mode = settings.theme, dynamic = settings.dynamicColor, expressive = settings.expressiveUi) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize().followHand().onPreviewKeyEvent { app.maket.data.TimeSpent.touch(); false }) {
        app.maket.ui.components.SheetHost {
            var screen by remember { mutableStateOf<Screen>(Screen.Home) }
            var docs by remember { mutableStateOf<List<DocumentMeta>>(emptyList()) }
            var loaded by remember { mutableStateOf(false) }
            var opening by remember { mutableStateOf<String?>(null) }

            suspend fun refresh() {
                docs = Repository.listDocuments()
                loaded = true
            }
            val measurer = rememberTextMeasurer()
            // (for big designs from Figma, laid out away from the screen)
            val farMeasurer = rememberTextMeasurer(cacheSize = 0)
            fun createExample(): Document = Example.document(nowMillis()).withFittedTexts(measurer)

            // Look for an update once per launch, quietly
            LaunchedEffect(Unit) { runCatching { app.maket.data.Updates.check() } }
            LaunchedEffect(Unit) { runCatching { app.maket.data.VideoStore.sweep() } }
            LaunchedEffect(settings.mcp, settings.mcpKey) { if (settings.mcp) app.maket.mcp.Mcp.start(settings.mcpKey) else app.maket.mcp.Mcp.stop() }
            LaunchedEffect(Unit) {
                refresh()
                if (!settings.seeded) {
                    if (docs.isEmpty()) {
                        Repository.save(createExample())
                        refresh()
                    }
                    updateSettings(settings.copy(seeded = true))
                }
                if (StartAt.words.isNotEmpty()) println("start: ${StartAt.words.joinToString(" ")}; files: ${docs.joinToString { "${it.id} ${it.name} ${it.updatedAt}" }}")
                if ("editor" in StartAt) docs.firstOrNull()?.let { m -> Repository.load(m.id)?.let { screen = Screen.Editor(it) } }
            }

            // The hours in the app and in each design
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); app.maket.data.TimeSpent.lookBack() }
            LaunchedEffect(Unit) { app.maket.data.TimeSpent.run { (screen as? Screen.Editor)?.doc?.id } }

            // A .noderaft file opened from outside: save it and open it right away
            val incoming = app.maket.ui.home.IncomingFiles
            // (not keyed by the queue's size: taking a file out of it would stop the effect before the file is open)
            LaunchedEffect(Unit) {
                var visits = 0
                androidx.compose.runtime.snapshotFlow { incoming.queue.size + incoming.figma.size }.collect { while (incoming.queue.isNotEmpty() || incoming.figma.isNotEmpty()) {
                    val fetch = if (incoming.figma.isNotEmpty()) incoming.figma.removeAt(0) else null
                    val (called, bytes) = if (fetch == null) incoming.queue.removeAt(0) else "" to ByteArray(0)
                    incoming.busy = true
                    try {
                        // (its own job: giving up on one file doesn't stop the next)
                        kotlinx.coroutines.coroutineScope {
                            val job = launch {
                                val say = { s: String -> incoming.saying = s }
                                val fig = when {
                                    fetch != null -> fetch(say)
                                    app.maket.figma.FigmaFile.isIt(bytes) -> { say(tr("Reading the Figma file…", "Читаем файл Figma…")); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { app.maket.figma.FigmaFile.read(bytes) } }
                                    else -> null
                                }
                                val taken = fig?.let { app.maket.figma.FigmaBridge.design(it, say) }
                                val doc = taken?.doc?.let { d -> say(tr("Laying out the texts…", "Раскладываем тексты…")); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { d.copy(pages = d.pages.map { p -> p.copy(nodes = app.maket.figma.FigmaBridge.keepRoom(p.nodes, taken.fonts, farMeasurer)) }).withFittedTexts(farMeasurer) } } ?: app.maket.data.DesignFiles.read(bytes)
                                if (doc == null) {
                                    // Not a design: a plugin, perhaps
                                    val found = if (fetch == null) app.maket.plugins.PluginReader.whatever(called, bytes) else null
                                    if (found == null || found.plugins.isEmpty()) { if (found?.trouble != null) incoming.failed = found.trouble else incoming.notOurs() }
                                    else { incoming.plugins = found.plugins.map { app.maket.plugins.PluginStore.add(it) } }
                                    return@launch
                                }
                                val saved = app.maket.data.DesignFiles.accept(doc, tr("file", "файл"))
                                app.maket.editor.PhotosAhead.decode(saved)
                                refresh()
                                screen = Screen.Editor(saved, ++visits)
                                incoming.note = taken?.note()
                                scope.launch { kotlinx.coroutines.delay(4000); app.maket.editor.PhotosAhead.forget() }
                            }
                            incoming.stop = { job.cancel() }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e
                    } catch (e: app.maket.figma.FigmaRefusal) { incoming.failed = e.say
                    } catch (e: app.maket.figma.PackError) { incoming.failed = tr("This Figma file is damaged or of a kind that can’t be read yet.", "Этот файл Figma повреждён или такого вида, который пока не читается.")
                    } catch (e: Throwable) { incoming.notOurs() } finally { incoming.busy = false; incoming.saying = null; incoming.stop = null }
                } }
            }

            AnimatedContent(
                targetState = screen,
                contentKey = { s -> if (s is Screen.Editor) "editor-" + s.doc.id + "-" + s.visit else s.toString() },
                transitionSpec = {
                    val forward = targetState !is Screen.Home
                    (fadeIn(tween(200, delayMillis = 60)) + scaleIn(spring(dampingRatio = 0.85f, stiffness = 380f), initialScale = if (forward) 0.92f else 1.06f))
                        .togetherWith(fadeOut(tween(110)) + scaleOut(tween(160), targetScale = if (forward) 1.04f else 0.96f))
                },
                label = "screens",
            ) { s ->
                when (s) {
                    Screen.Home -> HomeScreen(
                        docs = docs,
                        loaded = loaded,
                        opening = opening,
                        onOpen = { id ->
                            scope.launch {
                                opening = id
                                try {
                                    val d = Repository.load(id)
                                    if (d != null) {
                                        app.maket.editor.PhotosAhead.decode(d)
                                        screen = Screen.Editor(d)
                                        // (the editor has taken them by now)
                                        scope.launch { kotlinx.coroutines.delay(4000); app.maket.editor.PhotosAhead.forget() }
                                    }
                                } finally { opening = null }
                            }
                        },
                        onCreate = { t ->
                            val n = docs.size + 1
                            val doc = createDocument(if (t.preset == null) tr("Untitled", "Без названия") + " $n" else "${t.title} $n", t, nowMillis())
                            scope.launch {
                                Repository.save(doc)
                                refresh()
                            }
                            screen = Screen.Editor(doc)
                        },
                        onOpenExample = {
                            val doc = createExample()
                            scope.launch {
                                Repository.save(doc)
                                refresh()
                            }
                            screen = Screen.Editor(doc)
                        },
                        onRename = { id, name ->
                            scope.launch {
                                Repository.load(id)?.let { Repository.save(it.copy(name = name.trim(), updatedAt = nowMillis())) }
                                refresh()
                            }
                        },
                        onDuplicate = { id ->
                            scope.launch {
                                Repository.load(id)?.let {
                                    Repository.save(it.copy(id = newId(), name = it.name + tr(" copy", " (копия)"), createdAt = nowMillis(), updatedAt = nowMillis()))
                                }
                                refresh()
                            }
                        },
                        onDelete = { id ->
                            scope.launch {
                                Repository.delete(id)
                                refresh()
                            }
                        },
                        settings = settings,
                        onSettingsChange = updateSettings,
                        onFilesChanged = { scope.launch { refresh() } },
                    )
                    Screen.Settings -> SettingsScreen(settings, updateSettings, onBack = { screen = Screen.Home })
                    is Screen.Editor -> EditorScreen(
                        initial = s.doc,
                        settings = settings,
                        onSettingsChange = updateSettings,
                        onSave = { d -> scope.launch { Repository.save(d) } },
                        onExit = { d ->
                            AppLifecycle.pending = null
                            scope.launch {
                                Repository.save(d)
                                refresh()
                            }
                            screen = Screen.Home
                        },
                    )
                }
            }
            app.maket.ui.home.IncomingNotes()
        }
        }
    }
    }
}
}
