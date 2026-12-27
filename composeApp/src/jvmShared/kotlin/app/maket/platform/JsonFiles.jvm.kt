// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalSerializationApi::class)
actual fun <T> Json.toBytes(serializer: SerializationStrategy<T>, value: T): ByteArray =
    ByteArrayOutputStream(1 shl 16).also { encodeToStream(serializer, value, it) }.toByteArray()

@OptIn(ExperimentalSerializationApi::class)
actual fun <T> Json.fromBytes(serializer: DeserializationStrategy<T>, bytes: ByteArray): T =
    // (a small file is quicker as one string; a big one would be in memory three times over)
    if (bytes.size < 2_000_000) decodeFromString(serializer, bytes.decodeToString()) else decodeFromStream(serializer, ByteArrayInputStream(bytes))

actual fun writeWhole(path: String, bytes: ByteArray) {
    val f = File(path)
    f.parentFile?.mkdirs()
    val tmp = File("$path.tmp")
    tmp.writeBytes(bytes)
    if (!tmp.renameTo(f)) {
        f.writeBytes(bytes)
        tmp.delete()
    }
}

actual fun fileSink(path: String): app.maket.figma.ByteSink {
    val f = File(path); f.parentFile?.mkdirs()
    val out = java.io.BufferedOutputStream(java.io.FileOutputStream(f), 1 shl 16)
    return object : app.maket.figma.ByteSink {
        override fun write(b: ByteArray, from: Int, len: Int) = out.write(b, from, len)
        override fun close() = out.close()
    }
}

actual fun fileEnd(path: String, n: Int): String? = runCatching {
    java.io.RandomAccessFile(path, "r").use { f -> val l = f.length(); val b = ByteArray(minOf(l, n.toLong()).toInt()); f.seek(l - b.size); f.readFully(b); b.decodeToString() }
}.getOrNull()
