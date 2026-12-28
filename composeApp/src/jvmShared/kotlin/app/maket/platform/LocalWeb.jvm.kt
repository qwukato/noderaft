// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

actual object LocalWeb {
    @Volatile private var server: ServerSocket? = null
    private const val MOST = 8_000_000

    actual val here: Boolean get() = true

    actual fun start(port: Int, lan: Boolean, handle: suspend (path: String, origin: String?, body: String) -> String?): Int {
        stop()
        val at = if (lan) null else InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val ss = (port until port + 10).firstNotNullOfOrNull { p -> runCatching { ServerSocket(p, 16, at) }.getOrNull() } ?: return 0
        server = ss
        Thread {
            while (!ss.isClosed) {
                val c = runCatching { ss.accept() }.getOrNull() ?: continue
                Thread { runCatching { c.use { serve(it, handle) } } }.apply { isDaemon = true }.start()
            }
        }.apply { isDaemon = true; name = "noderaft-mcp" }.start()
        return ss.localPort
    }

    actual fun stop() { runCatching { server?.close() }; server = null }

    private fun InputStream.line(): String? {
        val b = StringBuilder()
        while (true) { val x = read(); if (x < 0) return if (b.isEmpty()) null else b.toString(); if (x == '\n'.code) return b.toString().trimEnd('\r'); if (b.length > 16_000) return null; b.append(x.toChar()) }
    }

    private fun serve(c: Socket, handle: suspend (String, String?, String) -> String?) {
        c.soTimeout = 120_000; c.tcpNoDelay = true
        val input = BufferedInputStream(c.getInputStream()); val out = c.getOutputStream()
        // (one connection serves many questions)
        while (true) {
            val first = input.line()?.split(' ') ?: return
            if (first.size < 2) return
            val head = HashMap<String, String>()
            while (true) { val l = input.line() ?: return; if (l.isEmpty()) break; val i = l.indexOf(':'); if (i > 0) head[l.take(i).trim().lowercase()] = l.substring(i + 1).trim(); if (head.size > 200) return }
            if (head["expect"]?.contains("100") == true) { out.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray()); out.flush() }
            val bytes: ByteArray = if (head["transfer-encoding"]?.contains("chunked", true) == true) {
                val all = java.io.ByteArrayOutputStream()
                while (true) { val n = input.line()?.substringBefore(';')?.trim()?.toIntOrNull(16) ?: return; if (n < 0 || all.size() + n > MOST) return; if (n == 0) { while (!input.line().isNullOrEmpty()) {}; break }; all.write(take(input, n) ?: return); input.line() }
                all.toByteArray()
            } else { val n = head["content-length"]?.toIntOrNull() ?: 0; if (n < 0 || n > MOST) return; take(input, n) ?: return }
            val (code, body) = if (first[0] != "POST") (if (first[0] == "GET" || first[0] == "DELETE") 405 else 404) to "" else {
                val r = runBlocking { handle(first[1].substringBefore('?'), head["origin"], bytes.toString(Charsets.UTF_8)) }
                if (r == null) 404 to "" else if (r.isEmpty()) 202 to "" else 200 to r
            }
            val say = body.toByteArray(Charsets.UTF_8); val close = head["connection"]?.contains("close", true) == true
            val name = when (code) { 200 -> "OK"; 202 -> "Accepted"; 405 -> "Method Not Allowed"; else -> "Not Found" }
            out.write(("HTTP/1.1 $code $name\r\n" + (if (code == 200) "Content-Type: application/json\r\n" else "") + (if (code == 405) "Allow: POST\r\n" else "") + "Content-Length: ${say.size}\r\nConnection: ${if (close) "close" else "keep-alive"}\r\n\r\n").toByteArray())
            out.write(say); out.flush()
            if (close) return
        }
    }

    private fun take(input: InputStream, n: Int): ByteArray? { val b = ByteArray(n); var i = 0; while (i < n) { val r = input.read(b, i, n - i); if (r < 0) return null; i += r }; return b }
}
