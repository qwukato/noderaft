// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import app.maket.platform.Lan
import app.maket.platform.LanHost
import app.maket.platform.LanPeer
import app.maket.platform.appDataDir
import app.maket.platform.decodeImage
import app.maket.platform.deflateBytes
import app.maket.platform.deleteFile
import app.maket.platform.encodePng
import app.maket.platform.imageFromArgb
import app.maket.platform.inflateBytes
import app.maket.platform.listFileNames
import app.maket.platform.readPixelsArgb
import app.maket.platform.readTextFile
import app.maket.platform.strokeOutline
import app.maket.platform.textRunPath
import app.maket.platform.unzip
import app.maket.platform.writeTextFile
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the iPhone version does with the system's own calls, run on a simulator. */
class PhonePartsTest {
    @Test
    fun files() {
        val path = appDataDir() + "/check/папка/file.txt"
        writeTextFile(path, "Привет, iPhone")
        assertEquals("Привет, iPhone", readTextFile(path))
        assertTrue("file.txt" in listFileNames(path.substringBeforeLast('/')))
        deleteFile(path)
        assertNull(readTextFile(path))
    }

    @Test
    fun codes() {
        for (size in listOf(0, 1, 100, 70_000, 400_000)) {
            val data = ByteArray(size) { (it * 31 + it / 7).toByte() }
            assertContentEquals(data, inflateBytes(deflateBytes(data)), "$size bytes")
        }
        assertNull(inflateBytes(byteArrayOf(7, 7, 7, 7)))
    }

    /** An archive made by another program: one stored file, one packed, one in a folder. */
    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun archives() {
        val files = unzip(Base64.decode(ZIP)).toMap()
        assertEquals(setOf("stored.txt", "folder/packed.txt"), files.keys)
        assertEquals("as it is", files["stored.txt"]!!.decodeToString())
        assertEquals("again and ".repeat(200), files["folder/packed.txt"]!!.decodeToString())
        assertTrue(unzip(byteArrayOf(1, 2, 3)).isEmpty())
    }

    @Test
    fun pictures() {
        val px = IntArray(16 * 8) { if (it % 2 == 0) 0xFF6750A4.toInt() else 0x80FF0000.toInt() }
        val back = assertNotNull(decodeImage(encodePng(assertNotNull(imageFromArgb(16, 8, px)))))
        assertEquals(16, back.width); assertEquals(8, back.height)
        val out = IntArray(4)
        readPixelsArgb(back, out, 0, 0, 4, 1)
        assertEquals(0xFF6750A4.toInt(), out[0])
    }

    /** A video: read, its first picture while it stands, then played to the end in its own time. */
    @Test
    fun video() = runBlocking {
        val path = app.maket.data.VideoStore.path(TestClip.NAME)
        app.maket.platform.writeBinaryFile(path, TestClip.bytes)
        val info = assertNotNull(app.maket.platform.videoInfo(path))
        assertEquals(160 to 120, info.width to info.height); assertTrue(info.sound); assertTrue(info.length in 1.8f..2.3f, "${info.length}")
        val p = assertNotNull(app.maket.platform.openVideo(path, 160, 120))
        fun red(b: androidx.compose.ui.graphics.ImageBitmap): Int {
            val o = IntArray(1)
            readPixelsArgb(b, o, b.width / 2, b.height / 16, 1, 1); assertTrue(o[0] and 255 > 120, "the blue band is on top")
            readPixelsArgb(b, o, b.width / 2, b.height * 3 / 4, 1, 1); return o[0] shr 16 and 255
        }
        val t = kotlin.time.TimeSource.Monotonic
        var first: androidx.compose.ui.graphics.ImageBitmap? = null
        val t0 = t.markNow()
        while (first == null && t0.elapsedNow().inWholeSeconds < 15) { first = p.frame(); turn() }
        assertTrue(red(assertNotNull(first, "the first picture comes while it stands")) < 60)
        p.play()
        val began = t.markNow(); var n = 0; var last = 0
        while (!p.ended && began.elapsedNow().inWholeSeconds < 15) { p.frame()?.let { n++; last = red(it) }; turn() }
        println("video: $n pictures, last $last, ${began.elapsedNow()}")
        assertTrue(p.ended, "ends"); assertTrue(n > 10, "$n pictures"); assertTrue(last > 150, "goes on: $last")
        p.close()
    }

    /** The main thread's own work goes on (the player's notices come there). */
    private fun turn() { platform.Foundation.NSRunLoop.currentRunLoop.runUntilDate(platform.Foundation.NSDate.dateWithTimeIntervalSinceNow(0.008)) }

    @Test
    fun outlines() {
        val line = Path().apply { moveTo(0f, 0f); lineTo(100f, 0f) }
        val o = assertNotNull(strokeOutline(line, 10f, 0, 0)).getBounds()
        assertEquals(Rect(0f, -5f, 100f, 5f), o)
        val t = assertNotNull(textRunPath("Aя", null, 400, false, 40f, 0f)).getBounds()
        assertTrue(t.width > 20f && t.height > 15f, "$t")
    }

    /** The network: a text, a file, a page that isn't there. */
    @Test
    fun network() = runBlocking {
        val base = "https://raw.githubusercontent.com/${AppInfo.REPO}/main"
        val text = app.maket.platform.httpGetText("$base/NOTICE.md")
        val file = app.maket.platform.httpGet("$base/composeApp/icons/noderaft.png")
        val gone = app.maket.platform.httpGet("$base/no-such-file")
        val nonsense = app.maket.platform.httpGetText("not an address")
        println("network: text ${text?.length}, file ${file?.size}, missing ${gone?.size}, nonsense ${nonsense?.length}")
        assertTrue(text != null && text.contains("Noderaft"), "a text: ${text?.take(60)}")
        assertTrue(file != null && file.size > 1000, "a file: ${file?.size}")
        assertNull(gone, "a page that isn't there")
        assertNull(nonsense, "not an address")
    }

    /** Both ends of the Wi-Fi link in one app: a question, an answer, a big file with Russian text, a refusal. */
    @Test
    fun link() = runBlocking {
        val big = "Дизайн ".repeat(60_000)
        Lan.start("Test ! phone", object : LanHost {
            override suspend fun handle(cmd: String, body: String?): String? = when (cmd) { "ECHO" -> body; "BIG" -> big; else -> null }
        })
        try {
            delay(700)
            val peer = LanPeer("x", "me", "127.0.0.1", Lan.port)
            assertEquals("привет", Lan.request(peer, "ECHO", "привет"))
            assertEquals(big, Lan.request(peer, "BIG"))
            assertEquals(big, Lan.request(peer, "ECHO", big))
            assertNull(Lan.request(peer, "WHAT"))
            assertNull(Lan.request(LanPeer("y", "nobody", "127.0.0.1", 9), "ECHO", "?"))
        } finally { Lan.stop() }
    }

    /** The engine of plugins here is the system's own: words, bytes, mistakes, lost promises, and an end to what runs in circles. */
    @Test
    fun pluginsRunHere() {
        val said = ArrayList<String>()
        fun engine() = app.maket.plugins.ScriptEngine { op, arg, bytes -> when (op) { "twice" -> arg + arg; "bytes" -> ByteArray(3) { (it + (bytes?.size ?: 0)).toByte() }; "no" -> throw Exception("not allowed"); else -> { said += "$op $arg"; null } } }
        val e = engine()
        e.run("globalThis.f = s => __host('twice', s) + '|' + Array.from(__host('bytes', '', new Uint8Array(5))).join(); globalThis.bad = () => { try { __host('no', '') } catch (x) { return x.message } }; globalThis.lost = () => { Promise.reject(new Error('nobody heard')) }", "a.js")
        assertEquals("Привет 🙂Привет 🙂|5,6,7", e.invoke("f", "Привет 🙂")); assertEquals("not allowed", e.invoke("bad", ""))
        val m = assertFailsWith<app.maket.plugins.ScriptError> { e.run("let a = 1\n\nnull.x", "code.js") }; assertTrue(m.message!!.contains("null") && m.where.contains("code.js"), "${m.message} / ${m.where}")
        e.invoke("lost", ""); assertTrue(said.any { it.startsWith("rejected") && "nobody heard" in it }, "$said")
        var stopped = false
        app.maket.plugins.scriptThread("t") { val c = engine(); kotlin.runCatching { app.maket.plugins.scriptThread("stop") { platform.posix.usleep(400_000u); c.stop() }; c.run("while (true) {}", "circle.js") }; stopped = true }
        repeat(100) { if (!stopped) platform.posix.usleep(100_000u) }
        println("plugin stops: $stopped, asked ${app.maket.plugins.askedToGoOn.value} times"); assertTrue(stopped, "it runs in circles, asked ${app.maket.plugins.askedToGoOn.value} times")
        e.close()
    }

    @Test
    fun aPluginDrawsHere() {
        val state = app.maket.editor.EditorState(app.maket.model.Document("d", "D", listOf(app.maket.model.Page("p", "P")))); state.canvasSize = androidx.compose.ui.geometry.Size(1000f, 800f)
        val p = app.maket.plugins.Plugin("q", mapOf("manifest.json" to "{\"name\":\"Q\",\"api\":\"1.0.0\",\"main\":\"code.js\"}", "code.js" to "for (let i = 0; i < 1000; i++) { const b = figma.createRectangle(); b.x = i % 40 * 110; b.y = Math.floor(i / 40) * 110; b.name = 'Квадрат ' + i }\nsetTimeout(() => { console.log(figma.currentPage.findAll(n => n.name.endsWith('7')).length); figma.closePlugin('ok') }, 50)"))
        val r = app.maket.plugins.PluginRun(p, state, null, null, app.maket.plugins.PluginAround(onScreen = { it() }))
        val t = app.maket.platform.nowMillis(); r.start(); repeat(300) { if (!r.over) platform.posix.usleep(100_000u) }
        println("plugin: ${app.maket.platform.nowMillis() - t} ms ${r.failed}"); assertEquals(null, r.failed); assertEquals(1000, state.page.nodes.size); assertTrue(r.console.any { it.text == "100" })
    }
}

private const val ZIP = "UEsDBBQAAAAAAAAAIVyzJE6WCAAAAAgAAAAKAAAAc3RvcmVkLnR4dGFzIGl0IGlzUEsDBBQAAAAAAAAAIVwAAAAAAAAAAAAAAAAHAAAAZm9sZGVyL1BLAwQUAAAACAAAACFcmKznpxwAAADQBwAAEQAAAGZvbGRlci9wYWNrZWQudHh0S0xPzMxTSMxLUUgcZY2yRlmjrFHWKGuUNURZAFBLAQIUAxQAAAAAAAAAIVyzJE6WCAAAAAgAAAAKAAAAAAAAAAAAAACAAQAAAABzdG9yZWQudHh0UEsBAhQDFAAAAAAAAAAhXAAAAAAAAAAAAAAAAAcAAAAAAAAAAAAAAIABMAAAAGZvbGRlci9QSwECFAMUAAAACAAAACFcmKznpxwAAADQBwAAEQAAAAAAAAAAAAAAgAFVAAAAZm9sZGVyL3BhY2tlZC50eHRQSwUGAAAAAAMAAwCsAAAAoAAAAAAA"
