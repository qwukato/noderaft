// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.data.Repository
import app.maket.model.Document
import app.maket.model.DocumentMeta
import app.maket.platform.Lan
import app.maket.platform.LanHost
import app.maket.platform.LanPeer
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

/** Saves a file that came from another device and returns its name (see [DesignFiles.accept]). */
internal suspend fun acceptIncoming(doc: Document, from: String): String = app.maket.data.DesignFiles.accept(doc, from).name

/** The design in an answer over Wi-Fi. */
private suspend fun designIn(answer: String?): Document? = answer?.let { app.maket.data.DesignFiles.read(it.encodeToByteArray()) }
private suspend fun designOut(doc: Document): String = app.maket.data.DesignFiles.pack(doc).decodeToString()

/** Devices connected by address stay known until the app closes. */
private var rememberedPeers: List<LanPeer> = emptyList()

/** .noderaft and .fig files opened from outside the app (double click on a computer, "Open with" on a phone), and designs coming from Figma by link. */
object IncomingFiles {
    val queue = androidx.compose.runtime.mutableStateListOf<Pair<String, ByteArray>>()
    /** Designs still to be fetched: each says how it goes. */
    val figma = androidx.compose.runtime.mutableStateListOf<suspend ((String) -> Unit) -> app.maket.figma.FigmaFile>()
    /** What is being done with the one coming in, when it takes long. */
    var saying by mutableStateOf<String?>(null)
    /** Gives up on it. */
    var stop: (() -> Unit)? = null
    /** It is open, but there is something to say about it. */
    var note by mutableStateOf<String?>(null)
    /** A file for Figma is ready: where it lies. */
    var made by mutableStateOf<String?>(null)
    /** …or it couldn't be made. */
    var unmade by mutableStateOf(false)
    /** A file is being fetched or read just now. */
    var busy by mutableStateOf(false)
    /** The last one couldn't be opened: why, for the person. */
    var failed by mutableStateOf<String?>(null)
    /** Plugins that came with it instead of a design: they are here now. */
    var plugins by mutableStateOf<List<app.maket.plugins.Plugin>>(emptyList())
    fun offer(bytes: ByteArray, name: String = "") { queue += name to bytes }
    fun notOurs() { failed = tr("This isn’t a Noderaft or Figma file, or it was damaged on the way. Ask for it once more.", "Это не файл Noderaft и не .fig, или он повредился по пути. Попросите прислать его ещё раз.") }
}

/** Over any screen while a file from outside is opening, and when it couldn't be opened. */
@Composable
internal fun IncomingNotes() {
    val colors = MaterialTheme.colorScheme
    // (a small file is there at once: nothing flashes)
    var long by remember { mutableStateOf(false) }
    LaunchedEffect(IncomingFiles.busy) { long = false; if (IncomingFiles.busy) { delay(250); long = true } }
    AnimatedVisibility(
        long && IncomingFiles.busy,
        enter = androidx.compose.animation.fadeIn(app.maket.ui.Motion.effects()), exit = androidx.compose.animation.fadeOut(app.maket.ui.Motion.effects()),
    ) {
        Box(Modifier.fillMaxSize().background(colors.scrim.copy(alpha = 0.32f)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
            Column(
                Modifier.padding(32.dp).clip(app.maket.ui.theme.rounded(28.dp)).background(colors.surfaceContainerHigh).padding(horizontal = 32.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                app.maket.ui.components.Busy(size = 44.dp)
                Text(
                    IncomingFiles.saying ?: tr("Opening the design…", "Открываем дизайн…"), style = MaterialTheme.typography.titleMedium, color = colors.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(min = 200.dp, max = 320.dp),
                )
                if (IncomingFiles.saying != null) androidx.compose.material3.TextButton(onClick = { IncomingFiles.stop?.invoke() }) { Text(tr("Cancel", "Отмена")) }
            }
        }
    }
    IncomingFiles.note?.let { what ->
        app.maket.ui.components.ModalMark { IncomingFiles.note = null }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { IncomingFiles.note = null },
            title = { Text(tr("Opened from Figma", "Открыто из Figma")) },
            text = { Text(what) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { IncomingFiles.note = null }) { Text(tr("Got it", "Понятно")) } },
        )
    }
    if (IncomingFiles.plugins.isNotEmpty()) {
        val l = IncomingFiles.plugins; val names = l.joinToString(", ") { "“${it.name}”" }; val ru = l.joinToString(", ") { "«${it.name}»" }
        app.maket.ui.components.ModalMark { IncomingFiles.plugins = emptyList() }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { IncomingFiles.plugins = emptyList() },
            title = { Text(if (l.size == 1) tr("Plugin added", "Плагин добавлен") else tr("Plugins added: ${l.size}", "Добавлено плагинов: ${l.size}")) },
            text = { Text(tr("$names — run it in any design: ⋮ → Plugins.", "$ru — запускается в любом дизайне: ⋮ → «Плагины».")) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { IncomingFiles.plugins = emptyList() }) { Text(tr("Got it", "Понятно")) } },
        )
    }
    IncomingFiles.made?.let { where ->
        app.maket.ui.components.ModalMark { IncomingFiles.made = null }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { IncomingFiles.made = null },
            title = { Text(tr("File for Figma is ready", "Файл для Figma готов")) },
            text = {
                Text(tr("$where\n\nIn Figma go to the home page, press Import and pick this file, or drop it there. An open design doesn’t take files: for that copy the layers here and paste them with Ctrl+V.",
                    "$where\n\nВ Figma откройте главную страницу, нажмите Import и выберите этот файл или перетащите его туда же. В открытый дизайн Figma файлы не принимает: туда скопируйте слои здесь и вставьте через Ctrl+V."))
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { IncomingFiles.made = null }) { Text(tr("Got it", "Понятно")) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { IncomingFiles.made = null; kotlinx.coroutines.MainScope().launch(app.maket.platform.ioDispatcher) { app.maket.platform.openLastExport() } }) { Text(tr("Show in folder", "Показать в папке")) } },
        )
    }
    if (IncomingFiles.unmade) androidx.compose.material3.AlertDialog(
        onDismissRequest = { IncomingFiles.unmade = false },
        title = { Text(tr("Couldn’t make the file", "Не удалось сделать файл")) },
        text = { Text(tr("There may be too little free space or memory. Try a part of the design: select screens and press Export → .fig file.", "Возможно, мало свободного места или памяти. Попробуйте часть дизайна: выделите экраны и нажмите «Экспорт» → «Файл .fig».")) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { IncomingFiles.unmade = false }) { Text(tr("Got it", "Понятно")) } },
    )
    IncomingFiles.failed?.let { why ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { IncomingFiles.failed = null },
            title = { Text(tr("Couldn’t open the file", "Не удалось открыть файл")) },
            text = { Text(why) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { IncomingFiles.failed = null }) { Text(tr("Got it", "Понятно")) } },
        )
    }
}

/**
 * Phone ⇄ Computer: open it on both devices on the same Wi-Fi, and files go straight across — no internet,
 * no account. A file sent back to where it came from updates that same file, so work can bounce between them.
 */
@Composable
fun NearbySheet(onDismiss: () -> Unit, onFilesChanged: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val me = remember { app.maket.platform.deviceName() }
    var peers by remember { mutableStateOf<List<LanPeer>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var openPeer by remember { mutableStateOf<String?>(null) }
    val theirFiles = remember { mutableStateMapOf<String, List<DocumentMeta>>() }
    val done = remember { mutableStateMapOf<String, Boolean>() }
    val busy = remember { mutableStateMapOf<String, Boolean>() }
    var myFiles by remember { mutableStateOf<List<DocumentMeta>>(emptyList()) }
    var manual by remember { mutableStateOf(rememberedPeers) }
    var myAddress by remember { mutableStateOf("") }
    var addrInput by remember { mutableStateOf("") }
    var connecting by remember { mutableStateOf(false) }
    val metaList = ListSerializer(DocumentMeta.serializer())

    // This device answers while the sheet is open
    DisposableEffect(Unit) {
        app.maket.platform.wifiLink(true)
        Lan.start(me, object : LanHost {
            override suspend fun handle(cmd: String, body: String?): String? = when (cmd) {
                "LIST" -> Repository.json.encodeToString(metaList, Repository.listDocuments())
                "GET" -> body?.let { id -> Repository.load(id) }?.let { designOut(it) }
                "PUT" -> {
                    val parts = body?.split('\n', limit = 2)
                    val doc = designIn(parts?.getOrNull(1))
                    if (doc == null || parts == null) null else {
                        val name = acceptIncoming(doc, parts[0])
                        message = tr("Received “$name” from ${parts[0]}", "Получен «$name» с ${parts[0]}")
                        Haptics.play(Haptic.CONFIRM)
                        onFilesChanged()
                        "OK"
                    }
                }
                else -> null
            }
        })
        onDispose {
            Lan.stop()
            app.maket.platform.wifiLink(false)
        }
    }
    // Keep looking for the other device
    LaunchedEffect(Unit) {
        myFiles = Repository.listDocuments()
        while (true) {
            myAddress = Lan.addresses().firstOrNull().orEmpty()
            val found = Lan.discover(1500)
            peers = found + manual.filter { m -> found.none { it.address == m.address } }
            searched = true
            delay(1200)
        }
    }

    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        Text(tr("Phone ⇄ Computer", "Телефон ⇄ Компьютер"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp))
        Text(
            tr(
                "Open this on both devices on the same Wi-Fi. Files go straight across — no internet, no account. Sending a file back updates it.",
                "Откройте это окно на обоих устройствах в одной сети Wi-Fi. Файлы передаются напрямую — без интернета и аккаунта. Отправленный обратно файл обновится.",
            ),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 16.dp),
        )
        val picker = rememberCoroutineScope()
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // This device
            val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
            Row(
                Modifier.fillMaxWidth().clip(app.maket.ui.theme.rounded(24.dp)).background(colors.primaryContainer).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val mine = if (app.maket.platform.isDesktopPlatform) Icons.Outlined.Computer else if (app.maket.platform.systemName == "iOS") Icons.Outlined.PhoneIphone else Icons.Outlined.PhoneAndroid
                Icon(mine, null, tint = colors.onPrimaryContainer)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(me, style = MaterialTheme.typography.titleMedium, color = colors.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (myAddress.isNotEmpty()) tr("This device · $myAddress", "Это устройство · $myAddress") else tr("This device · no Wi-Fi", "Это устройство · нет Wi-Fi"),
                        style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer.copy(alpha = 0.8f))
                }
                Box(Modifier.size(10.dp).graphicsLayer { alpha = pulse }.clip(CircleShape).background(colors.primary))
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(horizontal = 8.dp))
            }
            Text(tr("Nearby", "Рядом"), style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
            if (peers.isEmpty()) {
                Row(Modifier.fillMaxWidth().clip(app.maket.ui.theme.rounded(20.dp)).background(colors.surfaceBright).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    app.maket.ui.components.Busy(Modifier, 20.dp)
                    Text(
                        if (searched) tr("Looking… Open this screen on the other device too, on the same Wi-Fi.", "Ищем… Откройте этот экран и на другом устройстве, в той же сети Wi-Fi.")
                        else tr("Looking for your devices…", "Ищем ваши устройства…"),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp),
                    )
                }
            }
            peers.forEach { p ->
                val open = openPeer == p.id
                Column(Modifier.fillMaxWidth().clip(app.maket.ui.theme.rounded(20.dp)).background(colors.surfaceBright).animateContentSize()) {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            Haptics.play(Haptic.TICK)
                            openPeer = if (open) null else p.id
                            if (!open) scope.launch {
                                Lan.request(p, "LIST")?.let { runCatching { Repository.json.decodeFromString(metaList, it) }.getOrNull() }?.let { theirFiles[p.id] = it }
                                myFiles = Repository.listDocuments()
                            }
                        }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Devices, null, tint = colors.primary)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (open) tr("Tap to close", "Нажмите, чтобы свернуть") else tr("Tap to send or get files", "Нажмите, чтобы отправить или забрать файлы"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        val syncKey = "sync:${p.id}"
                        if (busy[syncKey] == true) app.maket.ui.components.Busy(Modifier.padding(horizontal = 12.dp), 20.dp)
                        else androidx.compose.material3.FilledTonalButton(onClick = {
                            busy[syncKey] = true
                            scope.launch {
                                val r = syncWith(p, me)
                                busy[syncKey] = false
                                message = if (r == null) tr("Couldn’t reach ${p.name}", "Не удалось связаться с ${p.name}")
                                else if (r.first + r.second == 0) tr("Everything is already the same", "Всё уже одинаковое")
                                else tr("Synced: ${r.first} received, ${r.second} sent", "Синхронизировано: получено ${r.first}, отправлено ${r.second}")
                                if (r != null) { Haptics.play(Haptic.CONFIRM); onFilesChanged(); myFiles = Repository.listDocuments(); theirFiles.remove(p.id) }
                            }
                        }) { Text(tr("Sync", "Синхронизировать")) }
                    }
                    AnimatedVisibility(open) {
                        Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
                            Text(tr("Send from this device", "Отправить с этого устройства"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                            if (myFiles.isEmpty()) Text(tr("No files here yet", "Здесь пока нет файлов"), style = MaterialTheme.typography.bodySmall, color = colors.outline, modifier = Modifier.padding(horizontal = 8.dp))
                            myFiles.forEach { m ->
                                val key = "send:${p.id}:${m.id}"
                                FileRow(m.name, done[key] == true, busy[key] == true, Icons.Outlined.Upload, tr("Send", "Отправить")) {
                                    busy[key] = true
                                    scope.launch {
                                        val doc = Repository.load(m.id)
                                        val ok = doc != null && Lan.request(p, "PUT", me + "\n" + designOut(doc)) == "OK"
                                        busy[key] = false
                                        if (ok) { done[key] = true; Haptics.play(Haptic.CONFIRM); message = tr("Sent “${m.name}” to ${p.name}", "«${m.name}» отправлен на ${p.name}") }
                                        else message = tr("Couldn’t send — is the sheet still open there?", "Не удалось отправить — окно на том устройстве открыто?")
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(tr("Get from ${p.name}", "Забрать с ${p.name}"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                            val theirs = theirFiles[p.id]
                            if (theirs == null) app.maket.ui.components.Busy(Modifier.padding(8.dp), 18.dp)
                            else if (theirs.isEmpty()) Text(tr("No files there", "Там нет файлов"), style = MaterialTheme.typography.bodySmall, color = colors.outline, modifier = Modifier.padding(horizontal = 8.dp))
                            theirs.orEmpty().forEach { m ->
                                val key = "get:${p.id}:${m.id}"
                                FileRow(m.name, done[key] == true, busy[key] == true, Icons.Outlined.Download, tr("Get", "Забрать")) {
                                    busy[key] = true
                                    scope.launch {
                                        val doc = designIn(Lan.request(p, "GET", m.id))
                                        busy[key] = false
                                        if (doc != null) {
                                            val name = acceptIncoming(doc, p.name)
                                            done[key] = true
                                            Haptics.play(Haptic.CONFIRM)
                                            message = tr("Got “$name”", "Получен «$name»")
                                            onFilesChanged()
                                            myFiles = Repository.listDocuments()
                                        } else message = tr("Couldn’t get the file", "Не удалось получить файл")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // When the router hides devices from each other: type the address shown on the other device
            Text(tr("Not showing up? Connect by address", "Не видно? Подключитесь по адресу"), style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.OutlinedTextField(
                    value = addrInput, onValueChange = { addrInput = it.filter { c -> c.isDigit() || c == '.' } },
                    singleLine = true, shape = app.maket.ui.theme.rounded(16.dp, 4.dp),
                    placeholder = { Text("192.168.1.20") },
                    supportingText = { Text(tr("The address under “This device” on the other one", "Адрес под «Это устройство» на другом устройстве")) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.FilledTonalButton(
                    enabled = !connecting && addrInput.count { it == '.' } == 3,
                    onClick = {
                        connecting = true
                        scope.launch {
                            val peer = LanPeer("ip:" + addrInput, addrInput, addrInput.trim(), 47821)
                            val ok = Lan.request(peer, "LIST") != null
                            connecting = false
                            if (ok) {
                                manual = manual.filter { it.address != peer.address } + peer
                                rememberedPeers = manual
                                if (peers.none { it.address == peer.address }) peers = peers + peer
                                openPeer = peer.id
                                message = tr("Connected to ${peer.address}", "Подключено к ${peer.address}")
                                Haptics.play(Haptic.CONFIRM)
                            } else message = tr("No answer — is this screen open there, on the same network?", "Нет ответа — этот экран открыт там, в той же сети?")
                        }
                    },
                    modifier = Modifier.padding(bottom = 20.dp),
                ) { Text(tr("Connect", "Подключить")) }
            }
            // Without Wi-Fi: a .noderaft file through any messenger or cable
            Text(tr("Or with a file", "Или файлом"), style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
            Row(
                Modifier.fillMaxWidth().clip(app.maket.ui.theme.rounded(20.dp)).background(colors.surfaceBright).clickable {
                    picker.launch {
                        val f = app.maket.platform.pickAnyFile(listOf("application/octet-stream", "application/json", "*/*")) ?: return@launch
                        if (app.maket.figma.FigmaFile.isIt(f.second)) { IncomingFiles.offer(f.second); onDismiss(); return@launch }
                        val doc = app.maket.data.DesignFiles.read(f.second)
                        if (doc == null) { message = tr("This isn’t a Noderaft file", "Это не файл Noderaft"); return@launch }
                        val name = acceptIncoming(doc, tr("file", "файл"))
                        message = tr("Opened “$name”", "Открыт «$name»")
                        onFilesChanged()
                        myFiles = Repository.listDocuments()
                    }
                }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Download, null, tint = colors.primary)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(tr("Open a .noderaft file", "Открыть файл .noderaft"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Send one from a file’s ⋮ → Share file", "Отправить: ⋮ у файла → «Поделиться файлом»"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Two-way sync with [peer]: what's newer there comes here, what's newer (or only) here goes there.
 * Returns (received, sent), or null when the other device didn't answer.
 */
internal suspend fun syncWith(peer: LanPeer, me: String): Pair<Int, Int>? {
    val list = ListSerializer(DocumentMeta.serializer())
    val theirs = Lan.request(peer, "LIST")?.let { runCatching { Repository.json.decodeFromString(list, it) }.getOrNull() } ?: return null
    val mine = Repository.listDocuments()
    val mineById = mine.associateBy { it.id }
    val theirsById = theirs.associateBy { it.id }
    var got = 0
    var sent = 0
    theirs.forEach { t ->
        val m = mineById[t.id]
        if (m == null || t.updatedAt > m.updatedAt) {
            val doc = designIn(Lan.request(peer, "GET", t.id))
            if (doc != null) { acceptIncoming(doc, peer.name); got++ }
        }
    }
    mine.forEach { m ->
        val t = theirsById[m.id]
        if (t == null || m.updatedAt > t.updatedAt) {
            val doc = Repository.load(m.id) ?: return@forEach
            if (Lan.request(peer, "PUT", me + "\n" + designOut(doc)) == "OK") sent++
        }
    }
    return got to sent
}

@Composable
private fun FileRow(name: String, done: Boolean, busy: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        when {
            busy -> app.maket.ui.components.Busy(Modifier.padding(12.dp), 20.dp)
            done -> Icon(Icons.Outlined.CheckCircle, null, Modifier.padding(12.dp), tint = colors.primary)
            else -> app.maket.ui.components.Tip(label) { IconButton(onClick = onClick) { Icon(icon, label, tint = colors.primary) } }
        }
        Spacer(Modifier.width(4.dp))
    }
}
