// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.maket.platform

import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.posix.memset
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2_
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

/** Raw DEFLATE (no header), as java.util.zip writes it with nowrap: codes made on any device open on any other. */
actual fun deflateBytes(data: ByteArray): ByteArray = memScoped {
    val z = alloc<z_stream>()
    memset(z.ptr, 0, sizeOf<z_stream>().convert())
    if (deflateInit2_(z.ptr, 9, Z_DEFLATED, -15, 8, Z_DEFAULT_STRATEGY, ZLIB_VERSION, sizeOf<z_stream>().convert()) != Z_OK) return ByteArray(0)
    val chunks = Chunks()
    val source = if (data.isEmpty()) ByteArray(1) else data
    val buf = ByteArray(32 * 1024)
    source.usePinned { from ->
        z.next_in = from.addressOf(0).reinterpret<UByteVar>()
        z.avail_in = data.size.convert()
        buf.usePinned { to ->
            do {
                z.next_out = to.addressOf(0).reinterpret<UByteVar>()
                z.avail_out = buf.size.convert()
                val r = deflate(z.ptr, Z_FINISH)
                chunks.add(buf, buf.size - z.avail_out.toInt())
            } while (r == Z_OK || r == Z_BUF_ERROR)
        }
    }
    deflateEnd(z.ptr)
    chunks.bytes()
}

actual fun inflateBytes(data: ByteArray): ByteArray? = inflateRaw(data, 0, data.size)

private fun inflateRaw(data: ByteArray, start: Int, length: Int): ByteArray? = memScoped {
    if (length <= 0) return null
    val z = alloc<z_stream>()
    memset(z.ptr, 0, sizeOf<z_stream>().convert())
    if (inflateInit2_(z.ptr, -15, ZLIB_VERSION, sizeOf<z_stream>().convert()) != Z_OK) return null
    val chunks = Chunks()
    val buf = ByteArray(64 * 1024)
    var ok = false
    data.usePinned { from ->
        z.next_in = from.addressOf(start).reinterpret<UByteVar>()
        z.avail_in = length.convert()
        buf.usePinned { to ->
            while (true) {
                z.next_out = to.addressOf(0).reinterpret<UByteVar>()
                z.avail_out = buf.size.convert()
                val r = inflate(z.ptr, Z_NO_FLUSH)
                val n = buf.size - z.avail_out.toInt()
                chunks.add(buf, n)
                if (r == Z_STREAM_END) { ok = true; break }
                if (r != Z_OK || n == 0 && z.avail_in == 0u) break
            }
        }
    }
    inflateEnd(z.ptr)
    if (ok) chunks.bytes() else null
}

private class Chunks {
    private val list = ArrayList<ByteArray>()
    fun add(b: ByteArray, n: Int) { if (n > 0) list += b.copyOf(n) }
    fun bytes(): ByteArray {
        val out = ByteArray(list.sumOf { it.size })
        var at = 0
        for (c in list) { c.copyInto(out, at); at += c.size }
        return out
    }
}

/** Reads an archive by the list at its end (stored and deflated entries, which is what fonts and icon packs come in). */
actual fun unzip(bytes: ByteArray): List<Pair<String, ByteArray>> = runCatching {
    fun u8(i: Int) = bytes[i].toInt() and 0xFF
    fun u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
    fun u32(i: Int) = u16(i) or (u16(i + 2) shl 16)
    var end = bytes.size - 22
    while (end >= 0 && u32(end) != 0x06054b50) end--
    if (end < 0) return emptyList()
    val out = mutableListOf<Pair<String, ByteArray>>()
    var p = u32(end + 16)
    repeat(u16(end + 10)) {
        if (u32(p) != 0x02014b50) return@runCatching out
        val method = u16(p + 10); val packed = u32(p + 20)
        val name = bytes.decodeToString(p + 46, p + 46 + u16(p + 28))
        val at = u32(p + 42)
        p += 46 + u16(p + 28) + u16(p + 30) + u16(p + 32)
        if (name.endsWith("/")) return@repeat
        val from = at + 30 + u16(at + 26) + u16(at + 28)
        val body = when {
            packed == 0 -> ByteArray(0)
            method == 0 -> bytes.copyOfRange(from, from + packed)
            method == 8 -> inflateRaw(bytes, from, packed)
            else -> null
        }
        if (body != null) out += name to body
    }
    out
}.getOrDefault(emptyList())
