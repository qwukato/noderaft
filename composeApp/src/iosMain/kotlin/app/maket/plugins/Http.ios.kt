// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.maket.plugins

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.HTTPBody
import platform.Foundation.HTTPMethod
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.posix.memcpy
import kotlin.coroutines.resume

internal fun NSData.bytesOf(): ByteArray { val n = length.toInt(); if (n == 0) return ByteArray(0); return ByteArray(n).also { b -> b.usePinned { memcpy(it.addressOf(0), bytes, length) } } }
internal fun ByteArray.data(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

actual suspend fun httpSend(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpAnswer? = suspendCancellableCoroutine { co ->
    val u = NSURL.URLWithString(url)
    if (u == null) { co.resume(null); return@suspendCancellableCoroutine }
    val request = NSMutableURLRequest(uRL = u)
    request.setHTTPMethod(method)
    headers.forEach { (k, v) -> request.setValue(v, forHTTPHeaderField = k) }
    if (body != null && method != "GET" && method != "HEAD") request.setHTTPBody(body.data())
    val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, _ ->
        val r = response as? NSHTTPURLResponse
        if (co.isActive) co.resume(if (r == null) null else HttpAnswer(r.statusCode.toInt(), NSHTTPURLResponse.localizedStringForStatusCode(r.statusCode), r.allHeaderFields.entries.associate { "${it.key}".lowercase() to "${it.value}" }, data?.bytesOf() ?: ByteArray(0)))
    }
    co.invokeOnCancellation { task.cancel() }
    task.resume()
}
