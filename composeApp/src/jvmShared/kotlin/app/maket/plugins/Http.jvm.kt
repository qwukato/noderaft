// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

actual suspend fun httpSend(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpAnswer? = withContext(Dispatchers.IO) {
    runCatching {
        var at = URL(url)
        for (hop in 0 until 6) {
            val c = at.openConnection() as HttpURLConnection
            c.connectTimeout = 20000; c.readTimeout = 120000
            // (it follows an address moved from http to https no further than this)
            c.instanceFollowRedirects = false
            try { c.requestMethod = method } catch (e: java.net.ProtocolException) { c.requestMethod = "POST"; c.setRequestProperty("X-HTTP-Method-Override", method) }
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (headers.keys.none { it.equals("User-Agent", true) }) c.setRequestProperty("User-Agent", "Mozilla/5.0 (Noderaft)")
            if (body != null && method != "GET" && method != "HEAD") { c.doOutput = true; c.setFixedLengthStreamingMode(body.size); c.outputStream.use { it.write(body) } }
            try {
                val code = c.responseCode
                val next = c.getHeaderField("Location")
                if (code in 300..399 && next != null && (method == "GET" || method == "HEAD")) { at = URL(at, next); continue }
                val data = (if (code in 200..399) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
                return@runCatching HttpAnswer(code, c.responseMessage.orEmpty(), c.headerFields.entries.filter { it.key != null }.associate { it.key.lowercase() to it.value.joinToString(", ") }, data)
            } finally { c.disconnect() }
        }
        null
    }.getOrNull()
}
