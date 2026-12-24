// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

actual fun <T> Json.toBytes(serializer: SerializationStrategy<T>, value: T): ByteArray = encodeToString(serializer, value).encodeToByteArray()

actual fun <T> Json.fromBytes(serializer: DeserializationStrategy<T>, bytes: ByteArray): T = decodeFromString(serializer, bytes.decodeToString())

actual fun writeWhole(path: String, bytes: ByteArray) = writeTextFile(path, bytes.decodeToString())
